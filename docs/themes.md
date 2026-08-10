# Themes: style + palette

[← Documentation index](README.md)

Two independent things you can freely mix, both under the **Umum** tab:

```jsonc
"style": "modern",                 // modern | pixel | terminal | minimal
"palette": "catppuccin-mocha",
"theme": { "accent": "#FF00AA" }   // optional per-colour override
```

**Style** controls how things are drawn: `modern` (gradient cards, curved lines, end dots), `pixel`
(hard corners, 18-block gauges, retro bar charts, Press Start 2P, anti-aliasing off), `terminal` (corner
brackets, CRT scanlines, VT323), `minimal` (flat and cheapest to draw).

**Palettes (12)** use the official values from well-established themes: `midnight` · `catppuccin-mocha` ·
`tokyo-night` · `nord` · `dracula` · `gruvbox` · `rose-pine` · `everforest` · `solarized` ·
`phosphor` (green CRT) · `amber` (amber CRT) · `neon`. The list is served by the phone at
`/palettes.json`, so the settings page and the phone can never disagree.

## Text scale

`"textScale"` (0.7–2.0, default 1.15) scales all the small text — titles, units, `list` rows, `sub` text.
Large numbers are excluded because they're already fitted to their cell. Small text auto-shrinks when it
doesn't fit, so raising the scale never causes collisions.
