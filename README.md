# 2% Star

A live star and constellation map for Android 8 and newer. Turn the phone and the sky turns with you.

## Features
- About 5,000 stars, 88 constellations, the planets, Sun, Moon with phase, Messier objects, Milky Way
- Motion mode (compass and tilt sensors), or drag and pinch
- Search with an arrow that guides you to the object
- Favorites, with a notification when one is high enough, the sky is dark and it is in a direction you can see
- Calendar: tap any date from 1900 to 2100 to see that night's sky
- Tonight list, rise and set times, meteor showers
- Six themes, including red night vision
- Sky events worked out on the phone: meteor showers, eclipses, supermoons, planet meetings and parades, with notifications
- Tap a constellation for its painted figure, altitude and story
- A Moon map with seas, craters, mountains and Apollo landing sites
- Fly through space: planet close-ups from real spacecraft maps, the solar system, nearby stars, the Milky Way and other galaxies ([picture credits](CREDITS.md))

Notifications cannot account for clouds, and may arrive some minutes late because the app does not use exact alarms.

## Updates
The app checks `update.json` on `main` when opened, about twice a day in the background, and every night around 3 AM. When `versionCode` is higher than its own, it downloads `release/2pctStar.apk` and installs it while the app is not on screen. A small "Update" tag shows on the sky until then. This needs "Allow from this source" once, and Android 12 or newer to install without a prompt.
To release: raise `versionCode` and `versionName` in `AndroidManifest.xml`, run `./publish.sh "what changed"`, then commit and push.
While this repository is private, the app needs a fine-grained GitHub token with read-only Contents access to this repository only (More > GitHub key for updates).

## Build
See the comments at the top of `build.sh`. `test/check.py` compares the sky math with PyEphem.

## Data
Stars, constellations and Messier objects come from d3-celestial (BSD license, `assets/d3-celestial-LICENSE.txt`).
