package org.matrix.vector.daemon.env

import android.util.Log
import org.matrix.vector.daemon.VectorIPC
import org.matrix.vector.daemon.data.FileSystem

private const val TAG = "VectorPreviousDaemon"

/**
 * Makes a starting daemon take over from one that is still running.
 *
 * Some root managers replay the module stages without ever stopping what the last pass started: an
 * emulated soft reboot restarts userspace, runs `service.sh` again, and leaves the daemon of the
 * previous pass alive beside the new one, so the framework ends up with two daemons and no
 * injection. A manager that does call `emulated-soft-reboot.sh` gets the previous daemon stopped
 * before this runs; this covers every manager that does not, and works without any support from
 * the root implementation: it only needs the daemon's own socket.
 *
 * Nothing here can make a boot worse. With no previous daemon the socket is missing or refuses the
 * connection, which is answered at once, and every path ends in the caller going on to take the
 * lock as it always did.
 */
object PreviousDaemon {
  private const val STOP_TIMEOUT_MS = 4000
  private const val LOCK_WAIT_MS = 3000L
  private const val LOCK_POLL_MS = 100L

  /** Asks an earlier daemon, if there is one, to clean up and exit. */
  fun askToStepAside() {
    if (!FileSystem.socketPath.toFile().exists()) return
    val stopped =
        runCatching { VectorIPC.requestStop(STOP_TIMEOUT_MS, quiet = true) }.getOrDefault(false)
    if (stopped) Log.i(TAG, "A previous daemon stepped aside")
  }

  /**
   * Takes the lock, waiting briefly for a daemon that just agreed to leave to hand it back: it
   * answers before it exits, so the lock can be a moment behind the answer.
   */
  fun acquireLock(): Boolean {
    if (FileSystem.tryLock()) return true
    var waited = 0L
    while (waited < LOCK_WAIT_MS) {
      Thread.sleep(LOCK_POLL_MS)
      waited += LOCK_POLL_MS
      if (FileSystem.tryLock()) return true
    }
    return false
  }
}
