#![forbid(unsafe_code)]

const METADATA_BATCH_MAGIC: u32 = 0x3146_504d; // "MPF1" in little-endian bytes.
const METADATA_FIELD_COUNT: usize = 5;
pub(crate) const MAX_BYTES: i32 = 64 * 1024 * 1024;
const METADATA_BATCH_MAGIC_V2: u32 = 0x3246_504d; // "MPF2" in little-endian bytes.

/// Normalized, reusable password-list search query.
///
/// The Android boundary only passes display metadata into this module. Secret
/// fields and ciphertext never cross the JNI boundary for list filtering.
pub(crate) struct SearchQuery {
    normalized: String,
    ascii: bool,
}

impl SearchQuery {
    pub(crate) fn new(query: &str) -> Self {
        let normalized = query.trim().to_lowercase();
        let ascii = normalized.is_ascii();
        Self { normalized, ascii }
    }

    pub(crate) fn is_empty(&self) -> bool {
        self.normalized.is_empty()
    }

    pub(crate) fn matches_value(&self, value: &str) -> bool {
        if self.is_empty() {
            return true;
        }
        if self.ascii {
            let query = self.normalized.as_bytes();
            return value
                .as_bytes()
                .windows(query.len())
                .any(|window| window.eq_ignore_ascii_case(query));
        }

        value.to_lowercase().contains(&self.normalized)
    }
}

/// Filters a versioned, secret-free metadata frame produced by Android.
///
/// Layout (little endian):
/// - u32 magic: MPF1 or MPF2
/// - u32 row count
/// - MPF2 prefixes each row with a u32 field count including optional fields.
/// - every row starts with five UTF-8 fields (title, username, website, app name,
///   package name), each encoded as `u32 byte_len` followed by raw bytes.
///
/// Parsing is allocation-free for field values: every candidate is borrowed
/// directly from the single JNI byte buffer. This keeps JNI traffic constant
/// per search instead of crossing the boundary once per field and row.
pub(crate) fn filter_metadata_batch(payload: &[u8], query: &SearchQuery) -> Option<Vec<i32>> {
    filter_rows(payload, |fields| {
        fields.iter().any(|value| query.matches_value(value))
    })
}

/// Kotlin already lowercased fields and whitespace-separated terms with Locale.ROOT.
pub(crate) fn filter_ime_batch(payload: &[u8], query: &[u8]) -> Option<Vec<i32>> {
    let mut terms = Vec::new();
    for term in std::str::from_utf8(query).ok()?.split(' ') {
        // Bound the number of prepared matchers. Kotlin handles longer pasted queries.
        if term.is_empty() || terms.len() == 64 {
            return None;
        }
        terms.push(memchr::memmem::Finder::new(term));
    }
    filter_rows(payload, |fields| {
        terms.iter().all(|term| {
            fields
                .iter()
                .any(|field| term.find(field.as_bytes()).is_some())
        })
    })
}

/// Kotlin has already normalized both the list metadata and query using invariant casing.
pub(crate) fn filter_normalized_batch(payload: &[u8], query: &[u8]) -> Option<Vec<i32>> {
    if query.is_empty() || std::str::from_utf8(query).is_err() {
        return None;
    }
    let finder = memchr::memmem::Finder::new(query);
    filter_rows(payload, |fields| {
        fields
            .iter()
            .any(|field| finder.find(field.as_bytes()).is_some())
    })
}

fn filter_rows(payload: &[u8], matches: impl Fn(&[&str]) -> bool) -> Option<Vec<i32>> {
    let mut cursor = BatchCursor::new(payload);
    let magic = cursor.read_u32()?;
    if magic != METADATA_BATCH_MAGIC && magic != METADATA_BATCH_MAGIC_V2 {
        return None;
    }

    let row_count = cursor.read_u32()? as usize;
    if payload.len() > MAX_BYTES as usize
        || row_count > (payload.len() - cursor.position) / (4 * METADATA_FIELD_COUNT)
    {
        return None;
    }
    let mut selected = Vec::new();
    selected.try_reserve_exact(row_count).ok()?;
    let mut fields = Vec::with_capacity(METADATA_FIELD_COUNT);
    for index in 0..row_count {
        fields.clear();
        let field_count = if magic == METADATA_BATCH_MAGIC_V2 {
            cursor.read_u32()? as usize
        } else {
            METADATA_FIELD_COUNT
        };
        if !(METADATA_FIELD_COUNT..=256).contains(&field_count) {
            return None;
        }
        for _ in 0..field_count {
            fields.push(cursor.read_utf8()?);
        }
        if matches(&fields) {
            selected.push(index as i32);
        }
    }

    if !cursor.is_finished() {
        return None;
    }
    Some(selected)
}

struct BatchCursor<'a> {
    bytes: &'a [u8],
    position: usize,
}

impl<'a> BatchCursor<'a> {
    fn new(bytes: &'a [u8]) -> Self {
        Self { bytes, position: 0 }
    }

    fn read_u32(&mut self) -> Option<u32> {
        let bytes = self.read_bytes(4)?;
        Some(u32::from_le_bytes([bytes[0], bytes[1], bytes[2], bytes[3]]))
    }

    fn read_utf8(&mut self) -> Option<&'a str> {
        let len = self.read_u32()? as usize;
        std::str::from_utf8(self.read_bytes(len)?).ok()
    }

    fn read_bytes(&mut self, len: usize) -> Option<&'a [u8]> {
        let end = self.position.checked_add(len)?;
        let bytes = self.bytes.get(self.position..end)?;
        self.position = end;
        Some(bytes)
    }

    fn is_finished(&self) -> bool {
        self.position == self.bytes.len()
    }
}

#[cfg(test)]
mod tests {
    use super::{
        filter_ime_batch, filter_metadata_batch, filter_normalized_batch, SearchQuery,
        METADATA_BATCH_MAGIC, METADATA_BATCH_MAGIC_V2,
    };

    fn encode_rows(rows: &[[&str; 5]]) -> Vec<u8> {
        let mut payload = Vec::new();
        payload.extend_from_slice(&METADATA_BATCH_MAGIC.to_le_bytes());
        payload.extend_from_slice(&(rows.len() as u32).to_le_bytes());
        for row in rows {
            for value in row {
                let bytes = value.as_bytes();
                payload.extend_from_slice(&(bytes.len() as u32).to_le_bytes());
                payload.extend_from_slice(bytes);
            }
        }
        payload
    }

    #[test]
    fn blank_query_matches_without_metadata_work() {
        let query = SearchQuery::new("   ");
        assert!(query.is_empty());
        assert!(query.matches_value(""));
    }

    #[test]
    fn ascii_query_is_case_insensitive() {
        let query = SearchQuery::new("GITHUB");
        assert!(query.matches_value("GitHub"));
        assert!(!query.matches_value("example.cn"));
    }

    #[test]
    fn ascii_query_matches_inside_unicode_text() {
        let query = SearchQuery::new("MUN");
        assert!(query.matches_value("账号 MUN-01 / München"));
    }

    #[test]
    fn unicode_query_uses_lowercase_fallback() {
        let query = SearchQuery::new("münchen");
        assert!(query.matches_value("MÜNCHEN"));
        assert!(!query.matches_value("Berlin"));
    }

    #[test]
    fn metadata_batch_returns_original_indices() {
        let rows = [
            ["GitHub", "octocat", "github.com", "", ""],
            ["Mail", "alice", "mail.example", "", ""],
            ["Android", "", "", "Monica", "takagi.ru.monica"],
        ];
        let payload = encode_rows(&rows);

        assert_eq!(
            filter_metadata_batch(&payload, &SearchQuery::new("GITHUB")),
            Some(vec![0])
        );
        assert_eq!(
            filter_metadata_batch(&payload, &SearchQuery::new("monica")),
            Some(vec![2])
        );
    }

    #[test]
    fn ime_terms_match_across_fields_but_not_across_rows() {
        let payload = encode_rows(&[
            ["中文 δς", "alice", "", "", ""],
            ["中文", "bob", "", "", ""],
            ["alice", "", "", "中文", ""],
        ]);
        assert_eq!(
            filter_ime_batch(&payload, "中文 alice".as_bytes()),
            Some(vec![0, 2])
        );
        assert_eq!(
            filter_ime_batch(&payload, "δς bob".as_bytes()),
            Some(vec![])
        );
        assert_eq!(filter_ime_batch(&payload, b"al ice al"), Some(vec![0, 2]));
        assert_eq!(filter_ime_batch(&payload, b"alice "), None);
        assert_eq!(filter_ime_batch(&payload, &[0xff]), None);
        assert_eq!(
            filter_ime_batch(&payload[..payload.len() - 1], b"missing"),
            None
        );
    }

    #[test]
    fn malformed_metadata_batch_is_rejected() {
        let mut payload = encode_rows(&[["one", "two", "three", "four", "five"]]);
        payload.pop();
        assert_eq!(
            filter_metadata_batch(&payload, &SearchQuery::new("one")),
            None
        );

        let mut payload = encode_rows(&[]);
        payload.extend_from_slice(&[0]);
        assert_eq!(
            filter_metadata_batch(&payload, &SearchQuery::new("anything")),
            None
        );
    }

    #[test]
    fn normalized_password_search_includes_custom_fields_without_crossing_boundaries() {
        let mut payload = Vec::new();
        payload.extend_from_slice(&METADATA_BATCH_MAGIC_V2.to_le_bytes());
        payload.extend_from_slice(&2u32.to_le_bytes());
        payload.extend_from_slice(&7u32.to_le_bytes());
        for value in ["title", "user", "", "", "", "account note", "tail"] {
            payload.extend_from_slice(&(value.len() as u32).to_le_bytes());
            payload.extend_from_slice(value.as_bytes());
        }
        payload.extend_from_slice(&7u32.to_le_bytes());
        for value in ["second", "", "", "", "", "account", "note tail"] {
            payload.extend_from_slice(&(value.len() as u32).to_le_bytes());
            payload.extend_from_slice(value.as_bytes());
        }
        assert_eq!(
            filter_normalized_batch(&payload, b"account note"),
            Some(vec![0])
        );
        assert_eq!(
            filter_normalized_batch(&payload, b"account note tail"),
            Some(vec![])
        );
        assert_eq!(
            filter_normalized_batch(&payload, b"note tail"),
            Some(vec![1])
        );
        for n in [0u32, 4, 257, u32::MAX] {
            payload[8..12].copy_from_slice(&n.to_le_bytes());
            assert_eq!(filter_normalized_batch(&payload, b"title"), None);
        }
    }
}
