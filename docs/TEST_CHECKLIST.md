# Manual device test checklist

Record phone, Android version, keyboard, PC, Windows build and transport for every run. All items are currently untested.

## Text
- [ ] English sentence with punctuation and autocorrect
- [ ] Bengali: `ক্ষ জ্ঞ ঞ্চ স্ত্র র্ক কিং বাংলাদেশ`
- [ ] Emoji, including `👨‍👩‍👧` and `🇧🇩`
- [ ] Suggestion picked mid-word; voice typing
- [ ] Backspace after a conjunct and after an emoji
- [ ] Enter, arrows, copy, paste
- [ ] Each of the above in Notepad, Word, Chrome, VS Code, Windows Terminal

## Mouse
- [ ] Move, tap, double-click, two-finger right-click
- [ ] Scroll up and down; drag and drop; sensitivity
- [ ] Disconnect during a drag releases the button

## Connection
- [ ] QR pairing, manual pairing, wrong code rejected, revoked device rejected
- [ ] Reconnect after Wi-Fi off/on, phone lock, receiver restart, PC sleep
- [ ] USB tethering on a network marked Public and Private

## Latency
- [ ] Median and p95 round trip on Wi-Fi 5 GHz, Wi-Fi 2.4 GHz and USB
