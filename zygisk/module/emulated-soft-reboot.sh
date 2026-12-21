#!/system/bin/sh
# Run by root managers that replay the module stages on an emulated soft reboot (the KernelSU
# family: KernelSU, KernelSU Next, SukiSU/TsukiSU, ReSukiSU, ...) before userspace is torn down.
# Managers without this stage (Magisk, APatch) never call it, which is harmless: the daemon also
# replaces a previous instance on its own when it starts, see PreviousDaemon in the daemon.
#
# The previous daemon is stopped gracefully so it can detach the dex2oat wrappers it mounted and
# hand its lock back. This must never fail the reboot, hence the unconditional exit 0.

MODDIR="${0%/*}"
cd "$MODDIR" || exit 1

if ! /system/bin/app_process -Djava.class.path="$MODDIR/daemon.apk" -Xnoimage-dex2oat \
    /system/bin --nice-name=VectorCli org.matrix.vector.daemon.Cli stop --emulated-soft-reboot; then
    log -p w -t Vector "Soft reboot: daemon unavailable or cleanup incomplete"
fi
exit 0
