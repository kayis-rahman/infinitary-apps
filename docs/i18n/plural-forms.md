# The plural forms a language gives

The message compiler lists the plural forms each catalog language gives in `PLURAL_FORMS` (`scripts/generate-messages.ts`) instead of asking the running Node's `Intl.PluralRules`.
Those rules follow the CLDR release a Node version carries: CLDR 49 lists `one` for Vietnamese and earlier releases do not, so one catalog cannot satisfy both.
An app whose own rules pick a form a message lacks shows `other`.
