# GptOS

GptOS is an Android-hosted virtual computer workspace with a responsive phone layout and a landscape desktop layout.

## Included in version 1.3
- Adaptive phone navigation and desktop workspace with a quick-launch dock
- Virtual Machine Manager with configurable guest name, vCPU count, RAM and virtual disk size
- Simulated guest boot/shutdown state and guest desktop app panels
- Persistent virtual folders and text documents
- File manager, document editor, recycle bin with restore/permanent delete, and autosaving notes
- Calculator, embedded WebView browser, arcade and app manager with app uninstall controls
- Theme and wallpaper customization
- APK build through GitHub Actions (Build GptOS APK workflow)

## Build
Push to main or master, or run Build GptOS APK manually from GitHub Actions. The workflow builds a debug APK and uploads it as an artifact named GptOS-debug.

## Important virtualization note
This version is a virtual-computer simulation running inside an Android app. The VM manager models guest hardware settings and a guest desktop, but it does not yet execute arbitrary ISO images, boot an independent Linux/Windows kernel, or provide hardware virtualization like VirtualBox/QEMU. That requires an actual emulator engine and substantial native integration.

GptOS does not replace the Android operating system.
