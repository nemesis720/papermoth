### PaperMoth

<p><img src="docs/icon.svg" width="96" alt="PaperMoth icon: a folded paper moth"></p>

An offline keyboard for Android that keeps your words to itself.

330 KB · Android 8.0 or later · no permissions · no internet · no ads or tracking · no third-party libraries

![PaperMoth in its four themes](docs/preview.png)

*Drawn from the app's own layout code by `tools/preview.sh`.*

#### Features

- English suggestions and autocorrect that allow for where your finger landed; backspace right after a fix undoes it
- Your own word list, which grows only when you add a word
- Emoji, symbols, accents, and number, phone and PIN pads
- Slide along the space bar to move the cursor; hold it to change keyboard
- Select all, cut, copy and paste buttons
- Four themes shared with [PaperWren](https://github.com/nemesis720/Gust), four key sizes, optional number row

#### Privacy

- **No permissions at all.** Without the internet permission, Android stops an app from opening network connections.
- **No learning.** PaperMoth saves its settings and the words you choose to add, and nothing else. Recent emoji are forgotten when the keyboard closes.
- **Password boxes** turn off suggestions and letter pop-ups, and block screenshots of the keys.
- **Other spell checkers** are turned off while you use PaperMoth, on Android 12 and later.
- **Paste** is done by the app you are typing in. PaperMoth never reads the clipboard.
- **No backups.** Your words are left out of cloud backup and phone-to-phone transfer.

`build.sh` stops if a permission appears, if the app contains code for the internet, clipboard, logs or files, or if anything outside `Store.java` saves data.

#### Changes

**0.6**

- New name and icon: Hush is now PaperMoth. It installs over Hush and keeps your settings and words

**0.5**

- Put the cursor in a word to see other spellings in the bar
- Turns off the phone's own spell checker while PaperMoth is in use, on Android 12 and later. It belongs to another app, and could read what you type
- Dialogs and messages in the settings use the theme's colours

**0.4**

- Suggestions are worked out in the background, so a key never waits for them
- The keyboard asks the app you are typing in far fewer questions
- The keys are drawn once and reused, and emoji scroll in step with the screen
- The word list is ready sooner after the keyboard starts
- Keys fade softly after a tap, and the edit buttons no longer flicker between words

**0.3**

- Removed vibration, which needs a permission to work on every phone
- Floating letters can be turned off at the top of the Typing settings
- Filled the gap in the PIN pad: 0 moved right, with symbols beside it

**0.2**

- Bigger keys: the old Large is now Medium, with two sizes above it
- Taps that land low or drift slightly now hit the key you meant
- Mixing up the PIN pad is clearly labelled and off by default
- Fixed the settings page asking you to switch to PaperMoth again after changing the look

**0.1**

- First version

#### Not included yet

Swipe typing, voice typing, next-word suggestions, and languages other than English.

#### Build

On Ubuntu 24.04:

```sh
sudo apt install aapt apksigner zipalign android-framework-res dalvik-exchange libandroid-23-java default-jdk zip
./build.sh
```

This runs the tests and makes `hush.apk`, signed with a throwaway test key. Set `KEYSTORE` and `KEYSTORE_PASSWORD` to use your own.

#### Acknowledgement

The developer acknowledges the usage of Claude code for coding assistance.

#### Licence

[GPL-3.0](LICENSE). `data/words.txt` is made by `tools/words.py` from [wordfreq](https://github.com/rspeer/wordfreq) data ([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)) and [SCOWL](http://wordlist.aspell.net/), with [naughty-words](https://github.com/LDNOOBW/naughty-words-js) (CC BY 4.0) used to keep rude words out of suggestions. `assets/emoji.txt` comes from [unicode-emoji-json](https://github.com/muan/unicode-emoji-json) (MIT).
