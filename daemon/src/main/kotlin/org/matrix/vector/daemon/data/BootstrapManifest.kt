package org.matrix.vector.daemon.data

import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import org.xmlpull.v1.XmlPullParser

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

/**
 * Reads just enough of a module's `AndroidManifest.xml` to build a usable [ApplicationInfo] when
 * `PackageParser` itself cannot, so [ConfigCache.getModulesForSystemServer] stops falling back to
 * an [ApplicationInfo] that carries nothing but a package name.
 *
 * `PackageParser` runs a long list of checks irrelevant to injecting a module into system_server --
 * valid `<activity>` entries, resource cross-references, signature expectations -- any one of which
 * throws away the whole parse. [AssetManager.openXmlResourceParser] is the platform's own, far more
 * forgiving reader of the same binary XML: it does not validate the document's shape at all, it
 * only decodes it, which is why it can still produce something where `PackageParser` refuses to.
 * The result is deliberately thin -- a package name and an SDK range are all `ConfigCache` needs
 * for the few fields it does not set by hand right after this call -- rather than an attempt to
 * reimplement manifest parsing.
 *
 * Ported from byemaxx/Vector-SR's "Read binary APK manifests when PackageParser fails during
 * bootstrap".
 */
object BootstrapManifest {

  /**
   * Reads [primaryPath] first -- the global-namespace path, which is what this daemon can usually
   * open this early in boot -- and [apkPath] (the path the caller actually has) if that fails and
   * the two differ. [expected] is the package the manifest must declare; a mismatch is treated the
   * same as any other read failure.
   */
  fun readWithFallback(primaryPath: String, apkPath: String, expected: String): ApplicationInfo {
    val info =
        try {
          read(primaryPath, expected)
        } catch (primaryFailure: Exception) {
          if (primaryPath == apkPath) throw primaryFailure
          try {
            read(apkPath, expected)
          } catch (localFailure: Exception) {
            primaryFailure.addSuppressed(localFailure)
            throw primaryFailure
          }
        }
    info.sourceDir = apkPath
    info.publicSourceDir = apkPath
    return info
  }

  fun read(path: String, expected: String): ApplicationInfo {
    val assets = AssetManager::class.java.getDeclaredConstructor().newInstance()
    try {
      val cookie =
          AssetManager::class
              .java
              .getMethod("addAssetPath", String::class.java)
              .invoke(assets, path) as Int
      require(cookie != 0) { "Cannot open $path" }

      val xml = assets.openXmlResourceParser(cookie, "AndroidManifest.xml")
      try {
        var event = xml.next()
        while (event != XmlPullParser.START_TAG && event != XmlPullParser.END_DOCUMENT) {
          event = xml.next()
        }
        require(
            event == XmlPullParser.START_TAG &&
                xml.depth == 1 &&
                xml.name == "manifest" &&
                xml.getAttributeValue(null, "package") == expected) {
              "Unexpected manifest for $expected in $path"
            }

        val info = ApplicationInfo()
        info.packageName = expected
        info.minSdkVersion = 1
        info.targetSdkVersion = 1

        event = xml.next()
        while (event != XmlPullParser.END_DOCUMENT) {
          if (event == XmlPullParser.START_TAG && xml.depth == 2 && xml.name == "uses-sdk") {
            val minSdk = xml.getAttributeIntValue(ANDROID_NS, "minSdkVersion", 1).coerceAtLeast(1)
            val target = xml.getAttributeIntValue(ANDROID_NS, "targetSdkVersion", minSdk)
            info.minSdkVersion = minSdk
            info.targetSdkVersion = if (target > 0) target else minSdk
          }
          event = xml.next()
        }

        info.sourceDir = path
        info.publicSourceDir = path
        return info
      } finally {
        xml.close()
      }
    } finally {
      assets.close()
    }
  }
}
