# VND ⇄ USD

An Elk-style converter for Vietnamese dong and US dollars. Instead of typing amounts, you see ten conversions at a time:

- Swipe left for bigger amounts, right for smaller.
- Tap a row to zoom in; use the ↑ label or Android's back gesture to zoom out.
- Tap ⇄ to switch between VND → USD and USD → VND.
- Coloured tags mark the amounts that match real Vietnamese banknotes.

The mid-market rate loads when the app opens, from [ExchangeRate-API](https://www.exchangerate-api.com) with the [Exchange API](https://github.com/fawazahmed0/exchange-api) as a backup. The last rate is kept for offline use, and you can enter your own bank or money-changer rate instead.

## Install

Open https://shreshththakur-pixel.github.io/vnd-usd/ in Chrome on Android, tap ⋮, then **Install app**. It opens full screen and works offline.

## Files

- `index.html`: the whole app
- `manifest.webmanifest`: app name, colours and icons for installing
- `sw.js`: offline support
- `icon-*.png`: app icons (standard and Android adaptive)
