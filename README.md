# Limbo Next

> **Fork notice**
>
> Limbo-Next is a fork of the original **Limbo Emulator** by **Max** (the original
> Limbo author). Upstream project: https://github.com/limboemu/limbo
>
> Fork maintained by: https://github.com/mgtewln
>
> This repository contains the **Android app source code only**. Native C/JNI
> sources (`src/main/jni`), QEMU patches, `jniLibs/`, `.so`/`.a` binaries, and
> firmware/disk-image assets are intentionally not included. The native components
> remain in the upstream Limbo project.

## What About This

This is depend on Limbo Source
https://github.com/limboemu/limbo.git
To Develop App

## Feature
1.UI Redesign with Google Material Design3

2.Use LLVM and Rust（Cranelift）Two JIT Engine to instend some TCG translate jobs, test（30% ~ 40%）improve（Expensive）

3.Audio Use Android AAUDIO to let delay in 1～20ms

4.Display use Android AnativeWindow to Show,not SDL2 and other

5.Mesa GPU（Aderon/Mail）GPU Can use direx3D accel in this app

6.Arch Avaliable: x86_64（non）,arm64
