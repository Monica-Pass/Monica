package takagi.ru.monica.credentialexchange

/** Safe for diagnostics: no incoming values or decoder exception messages. */
internal class InvalidPasskeyField(val reason: CxfCredentialCodec.SkipReason) : IllegalArgumentException(reason.name)
