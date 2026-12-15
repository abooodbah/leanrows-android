# Chinese and Japanese text

`app/src/main/res/values-zh-rCN/strings.xml` and
`app/src/main/res/values-ja/strings.xml` hold desktop LeanRows' own Simplified
Chinese and Japanese text, from its string tables at the tag in
`desktop-tag.txt`. No text in them is written for the phone.

- `mapping.json` pairs each Android string with the desktop key that says the
  same thing. `"match": "same"` means the desktop's English is the phone's
  English, apart from letter case, an ellipsis, an access key or the status
  bar's `|`. `"near"` means the same control or message with other English
  words on the phone; the pull request that added the languages lists them.
  `"arguments"` numbers the desktop's `{name}` placeholders as `%1$s`,
  `%2$s`. `"before"` is put in front where the phone's English starts with
  its own separator.
- `desktop.json` is the desktop's English, Chinese and Japanese for those keys.
- `generate.py` writes the two `strings.xml` files from these and prints the
  strings that exist only on Android. Those stay in English until they are
  translated.

To read the desktop's tables again and write the files:

```sh
git clone https://github.com/abooodbah/leanrows desktop
python3 tools/l10n/generate.py desktop
```

Without a checkout it writes the files from `desktop.json`. `StringsTest`
checks that every Chinese and Japanese string is the desktop's text with only
the changes `generate.py` describes, that the arguments match the English
and that no string exists only in a translation.
