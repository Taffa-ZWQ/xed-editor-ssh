package com.rk.terminal

private const val ROOTFS_BASE = "https://github.com/Xed-Editor/Karbon-PackagesX/releases/download/ubuntu"

const val ROOTFS_ARM = "$ROOTFS_BASE/ubuntu-base-24.04.3-base-armhf.tar.gz"
const val ROOTFS_ARM64 = "$ROOTFS_BASE/ubuntu-base-24.04.3-base-arm64.tar.gz"
const val ROOTFS_X64 = "$ROOTFS_BASE/ubuntu-base-24.04.3-base-amd64.tar.gz"

/**
 * Rootfs bundled into the APK, so no download is needed on first run.
 *
 * The file lives in `app/src/main/assets/` (~29 MB gzipped) and is shared by every flavour. Only arm64 devices use it;
 * other ABIs (mostly emulators) fall back to downloading [ROOTFS_X64] or [ROOTFS_ARM].
 */
const val BUNDLED_ROOTFS_ASSET = "arm64-v8a/ubuntu.rootfs"

/** The only ABI the APK ships a bundled rootfs for. */
const val BUNDLED_ROOTFS_ABI = "arm64-v8a"
