# Translating Hush

Hush is written in English. Translations are made on Crowdin and pulled into the repository by CI; nobody edits
`values-<lang>` files by hand.

## For translators

1. Open the Hush project on Crowdin (the link is in the README once the project is public) and pick your language.
   Ask for a language that isn't listed in an issue.
2. Translate, then ask for proofreading: only approved strings are pulled into the app.
3. Things to keep exactly as they are:
   - placeholders: `%1$s`, `%2$d`, `%%` (their order may change, their text may not);
   - `\n` (a line break) and `\'` (an apostrophe);
   - product and feature names owned by someone else: Hush, Sony, Jabra, Apple, EarPods, LDAC, aptX, DSEE,
     Speak-to-Chat, AutoEq, Sound Connect, Find Hub, model names such as WH-1000XM4.
4. Style: short, plain, the way the phone's own settings are written. No exclamation marks. Address the reader
   directly ("your headphones"). When a string is a button, keep it to one or two words.
5. Plurals: fill every form your language has; Crowdin shows them.

What isn't translated yet falls back to English, so a partly translated language is still usable.

## For developers

- **Where text lives.** Every module keeps its own `src/main/res/values/strings.xml` (`app`, `ui`, `devices/api`,
  `devices/<brand>`, `wear`, `tv`, `plugins/<name>`). A string belongs to the module that shows it.
- **In code.** `stringResource(R.string.key)` in composables, `context.getString` elsewhere, `pluralStringResource`
  for counts. Use positional placeholders (`%1$s`) and never build a sentence by gluing pieces together. Mark
  what must not be translated with `translatable="false"`.
- **Not everything is moved yet.** Everything a composable draws directly is in resources, templates included.
  Still in Kotlin: text made outside composables: label tables and enums (`Labels`, `Feature`, `BatteryPart`,
  `Activity`), settings rows a controller returns as data (`SettingsGroup` in the brand modules), model how-tos and
  notices, notifications, widgets, Wear tiles and complications. Those need a string id or a `Context` carried to
  where the text is made, one file at a time.
- **After adding a screen**, `scripts/extract-strings.py --deep --write` moves its literals for you: it rewrites
  everything that reads like interface text, then you compile and `--revert build.log` puts back the lines the
  compiler rejects (text outside a composable), and `--prune` drops what ended up unused. Read the diff: the script
  names keys after the first words and turns `"$n devices"` into `%1$s devices`, which should become `<plurals>`.
- **Crowdin.** `crowdin.yml` maps `**/src/main/res/values/strings.xml` to `values-<android code>/strings.xml`.
  `.github/workflows/translations.yml` uploads the sources on every push to `main` that touches them and opens a
  "Translations from Crowdin" pull request with approved translations. It needs two repository secrets:
  `CROWDIN_PROJECT_ID` and `CROWDIN_PERSONAL_TOKEN`; without them the job does nothing.
- **The language list** in Android's per-app language settings is generated from the `values-<lang>` folders
  (`generateLocaleConfig` in `app/build.gradle.kts`, source locale in `app/src/main/res/resources.properties`), so a
  merged translation shows up there by itself.
- **Checks.** The Build workflow runs lint on translation pull requests: a translation that drops or mangles a
  placeholder fails `StringFormatMatches` / `StringFormatInvalid` before it is merged.
