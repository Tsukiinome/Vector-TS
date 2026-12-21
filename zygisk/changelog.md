Vector-TS 1.0 is the first release of this fork: a rebrand of [Vector](https://github.com/JingMatrix/Vector) by JingMatrix, with a batch of fixes and features — some ported and adapted from [byemaxx/Vector-SR](https://github.com/byemaxx/Vector-SR), some original — all written to work the same way on every root implementation (KernelSU, KernelSU Next, TsukiSU, Magisk, APatch), not tuned for one phone.

### 🔁 Survives an emulated soft reboot, on any root manager
Some root managers (the KernelSU family) replay a module's stages on a "soft reboot" without stopping the previous daemon first, leaving two daemons fighting over the same hooks and the framework dead in the water. A new daemon now asks whatever daemon is already running to step aside over its own CLI socket *before* it tries to take the lock — this doesn't depend on any manager calling a special script, so it also covers Magisk and APatch. A dedicated `emulated-soft-reboot.sh` module script gives managers that do have that stage a clean, explicit way to ask for it. On shutdown, every stacked layer of the dex2oat wrapper is unmounted, not just the top one — so a daemon that gets replaced never leaves the next one hooking on top of stale mounts.

### 🪶 Smaller, leaner native code
Every native target now builds with hidden symbol visibility, per-symbol sections (`-ffunction-sections`/`-fdata-sections` + `--gc-sections`) and thin LTO in release builds, across all four ABIs. Less to load, less to page in. If your phone feels a bit snappier on this build than on upstream Vector, this is very likely why.

### 🛡️ A more resilient dex2oat wrapper
The `dalvik.vm.dex2oat-flags` property fallback used to toggle on *every* mount/unmount, including transient ones (SELinux flipping to permissive and back). It's now a separate, failure-only path: it only engages once the wrapper mount is confirmed broken, and reverts once a later mount succeeds again — so it no longer churns the property area for nothing.

### 📋 A manifest fallback for modules `PackageParser` can't read
When building the list of modules to inject into `system_server`, a module whose manifest `PackageParser` rejects used to come through with next to no info attached. It now falls back to reading the same binary manifest through the platform's own `AssetManager`, which is considerably less strict.

### 🔗 Share a release asset
Every asset row in a release's picker now has its own share button, separate from the one that installs it — so you can hand a teammate the download link without installing it yourself first.

### 🌐 Choose where the module catalogue loads from
The Store can now load the module catalogue from the main site, its mirror, or try one then fall back to the other automatically — configurable from the settings sheet.

### ✅ Regression tests, and two real bugs they caught
Ported Vector-SR's host-run regression test suite (native + daemon shell script, no device or emulator needed, runs in CI on every push). Writing and running them for real surfaced two genuine, pre-existing bugs:
- A 1-byte buffer overflow in the native logger (`logging.h`) when a single log line hit the buffer's exact size.
- The daemon's resource-cache isolation mount had no error checking at all — a failed `mount` used to let the daemon start up unprotected instead of failing loudly.

Both are fixed.

### 🏷️ Proper naming
Builds used to call themselves `Vector-vcanary-3120` — a leftover of how the canary tags collided with the stable-version lookup. Builds and their zip files are now plainly named `Vector-TS-<build number>`.

### 🧹 A simpler Home screen
Dropped the "Try a canary" and "Discussions" buttons, and the whole commit/contributor activity feed at the bottom of the Home screen — more noise than use for most people. "Review a change" and "Report a problem" stay, and now point at this fork instead of upstream Vector.

### 🏗️ Full rebrand
Every user-facing name, link and author field now says Vector-TS / Tsukiinome, while keeping Vector's own GPLv3 copyright and attribution intact, as the license requires.

---

*As always with a fork: this one runs on JingMatrix's work on Vector, with ideas from byemaxx's Vector-SR along the way. Thanks to both.*
