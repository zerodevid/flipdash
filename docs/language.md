# Language

[← Documentation index](README.md)

FlipDash ships in **Indonesian** and **English**. One setting covers both the settings page in your
browser and the text the phone draws on the cover screen, because both read the same `"lang"` key from
`config.json`.

```jsonc
"lang": "id"      // id | en   (default: id)
```

## Switching

Three ways, all equivalent — they all write the same key:

- **Umum** (General) tab → the **Bahasa** (Language) card at the top.
- `⌘K` / `Ctrl+K` → type the language name.
- Edit `"lang"` on the **JSON** tab, or `./fd config put`.

The change applies immediately: the page re-renders and the phone redraws without a restart.

<p align="center">
  <img src="img/ui-umum-en.png" width="900" alt="The General tab in English, with the Language card at the top showing a dropdown set to English">
</p>

**Just looking, not switching.** `?lang=en` on the URL shows *this browser* in another language without
touching the config or the phone — useful for a screenshot, or when someone else needs to read your
screen. `./fd ui` opens the page in whatever the config says.

## What it translates

| | |
|---|---|
| The whole settings page | tabs, forms, buttons, toasts, dialogs, the command palette, error messages |
| Text the phone draws | the long-press menu, the alarm's **TUNDA**/**MATIKAN** buttons, `waiting for data…`, `no alarms`, `no messages yet`, the ntfy status line, the "config is empty" and "every page is off" screens |
| Day names and dates | `Sen Sel Kam` ↔ `Mon Tue Thu`; the `clock` widget's date line follows the language's locale (`Sen, 10 Agu` ↔ `Mon, 10 Aug`) |
| Duration units | `3h 6j` ↔ `3d 6h` |

## What it does not translate

**Anything you typed.** Page names, widget titles, `text` widget contents, data source ids, alarm
labels and ntfy topics stay exactly as you wrote them — they are your data, not UI. A page you named
`sistem` stays `sistem` in English.

The same goes for names that are the same in every language: exchange names (Binance, Bybit), palette
names (Catppuccin Mocha, Gruvbox Dark), and raw values from an API.

**Application logs** are English-only. They are read through `./fd log`, by whoever is debugging — not
on a 1.9" screen.

> Widgets created *while* a language is active get their default title in that language — "CPU gauge"
> from the template gallery lands as `cpu` either way, but a template whose title is a word (`Unduh` /
> `Download`) keeps whichever language created it. Rename it if you switch later; it is only a string
> in your config.

## Adding a language

Nothing here is generated; a new language is two files, and a half-finished one is safe to ship.

**Both dictionaries use the Indonesian text itself as the key.** There are no invented ids like
`btn.save`, and a key with no translation falls back to Indonesian rather than rendering blank — so you
can add fifty strings, reload, and see exactly how far you got.

**1. The settings page** — [`app/src/main/assets/i18n.js`](../app/src/main/assets/i18n.js):

```js
window.FD_LANGS = {
  id: {name: 'Bahasa Indonesia', locale: 'id-ID'},
  en: {name: 'English',          locale: 'en-GB'},
  de: {name: 'Deutsch',          locale: 'de-DE'}     // ← new
};

window.FD_I18N.de = {
  'Simpan ke HP': 'Auf dem Telefon speichern',
  'halaman {n}': 'Seite {n}',                          // {…} placeholders are filled at runtime
  …
};
```

`locale` is a BCP 47 tag; it drives `toLocaleDateString` for the clock widget's date line.

**2. The phone** — [`core/I18n.kt`](../app/src/main/java/id/zero/flipdash/core/I18n.kt): add the locale to
`locales`, a map of the ~30 on-device strings, and register it in `dicts`. That file lists every string
the phone can draw, so it is short.

**Finding what you missed.** Open the settings page in the new language, click through every tab and
dialog, then in the browser console:

```js
[...FD_MISSING]        // every key that fell back to Indonesian
```

It records keys as they are requested, so it only ever lists strings you actually reached. Expect some
noise: proper nouns, values from your own config, and already-translated text that passes through the
translator a second time all show up there and need no entry.

### Two conventions worth knowing

**Namespaced keys.** Short words that could collide with something a user typed are prefixed:
`@day:Sen`, `@unit:j`. If a prefixed key has no translation the prefix is stripped, so the Indonesian
still reads correctly.

**Multi-line keys.** A long sentence written in the source as `'A ' + 'B'` arrives at the translator as
one joined string, so the dictionary needs a *computed* key:

```js
['Panel Z Flip 3 tidak kotak sempurna. Geser sampai isi layar tidak terpotong di pojok. ' +
 'Nilainya juga dipakai untuk memangkas sudut kanvas.']: 'The Z Flip 3 panel is not …',
```

## How it works

The settings page has one DOM factory, `el()`, and every piece of UI text passes through it — so
translation happens there, once, instead of at ~500 call sites. The same trick covers the canvas preview
via `text()`/`textFit()`, and `title`/`placeholder`/`aria-label` attributes. Only strings assembled
around a variable need an explicit `T('… {x} …', {x})`.

`i18n.js` is served by the phone at `/i18n.js` and, like `/fonts/`, is **exempt from `configToken`** —
the browser has to fetch it before the page can attach a token. It contains no configuration.

If `/i18n.js` fails to load entirely, the page falls back to Indonesian and keeps working.
