# Universal Remote (Android)

1. Install Android Studio. Open this folder (File > Open). Let Gradle sync.
2. Plug in your phone (USB debugging on) and press Run, or Build > Build APK(s).
3. Phone and TV must be on the same Wi-Fi.

Per brand:
- Roku: enable Settings > System > Advanced > External control > Network access.
- Samsung: TV will show an "Allow" prompt the first time. Newest models (2020+) may require port 8002/wss + token.
- LG: TV shows a pairing prompt the first time; accept it.
- Sony: Settings > Network > Home network > IP control > set Authentication to "Normal and Pre-Shared Key", set a PSK, enter it in the app.
- IR: only works if your phone has an IR blaster. IR codes are generic and may need adjusting.

## Get the APK without Android Studio
1. Create a free GitHub account and a new repository.
2. Upload all files of this folder (keep the .github folder).
3. Open the Actions tab > "Build APK" > wait ~3 minutes.
4. Open the finished run, download "UniversalRemote-APK", unzip it, and send app-debug.apk to your phone.
5. On the phone, allow "install unknown apps" and open the file.

## IR devices without built-in codes (TCL IR, Starsat, others)
Choose "TCL (IR)", "Starsat (IR)" or "Other IR device", pick a button, and tap Next until the device reacts, then Save. Repeat for each button.
Needs a phone with an IR blaster. TCL Roku TVs work over Wi-Fi with the Roku option.
