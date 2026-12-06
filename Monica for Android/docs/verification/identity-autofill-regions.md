# Identity autofill region data

The optional identity enhancement uses a pinned offline administrative-name table from [modood/Administrative-divisions-of-China](https://github.com/modood/Administrative-divisions-of-China/blob/dc3a1d7acd85ca1b0979543e9259604142c52e8e/dist/pc-code.json).

- Snapshot: dc3a1d7acd85ca1b0979543e9259604142c52e8e (2023-09-13T01:31:33Z).
- Original pc-code.json SHA256: 809d72fa8f1eca68a6843618ab95a6819f6f42a37ee2d97c573fc5c26d9ad9bd.
- License: [WTFPL version 2](../licenses/administrative-divisions-WTFPL.txt).
- 34 province-level rows: 31 source rows plus Taiwan, Hong Kong and Macao names/codes. Province aliases remove province/municipality suffixes; the five autonomous-region short names are explicit. Accept two-digit, six-digit padded and CN-numeric province codes.
- 369 city-level rows: preserve source names and codes; add the exact suffix-free alias only for names ending in 市. The four direct-controlled municipalities use their own city names and common xx01/xx0100 form codes; their districts are not misclassified as cities. Other directly administered rows retain their full source names.
- This is a 2023 data snapshot, not a live or exhaustive administrative register. No automatic geopolitical, district, traditional-character, pinyin, single-character abbreviation or arbitrary suffix conversion is performed. Unknown names still use existing exact-text matching.
- Country context must be CN/China (or a recognized Chinese country name). With no country, a known Chinese name on one side is required; bare number-to-number conversion is refused. Explicit non-CN country blocks these additional equivalences.
- A list is filled only if exactly one displayed option matches. Repeated equivalent options are ambiguous even if one label equals the stored value. No stored identity is changed.
