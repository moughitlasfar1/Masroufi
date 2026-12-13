# Masroufi Security Hardening & 2027 DEX Optimization ProGuard / R8 Rules

# Preserve line numbers for crash diagnostics while hiding original source file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Kotlin metadata, generic signatures, and annotations required by Firestore, Room & Compose
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep class kotlin.Metadata { *; }

# SEC-09: Strip Android Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

# SEC-09: Keep ONLY the Firestore @IgnoreExtraProperties / @Keep data models that require reflection;
# allow R8 to shrink and obfuscate com.example.security, com.example.domain, and repository logic.
-keep class com.example.data.UserProfile { *; }
-keep class com.example.data.TransactionItem { *; }
-keep class com.example.data.AccountItem { *; }
-keep class com.example.data.EnvelopeConfig { *; }
-keep class com.example.data.FinancialItem { *; }
-keep class com.masroufi.credit.data.SavedCreditEntity { *; }

# Firebase, Jetpack Credential Manager & Google Identity:
# Rely on each AAR's official consumer ProGuard rules instead of blanket library-wide wildcard keeps
# so R8 can strip unused SDK code and improve release DEX shrinking/obfuscation ratios.
-keepnames class * implements com.google.firebase.firestore.DocumentSnapshot
-keep class com.google.firebase.components.ComponentRegistrar
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
-keep class androidx.credentials.playservices.CredentialProviderPlayServicesImpl {
    public <init>(android.content.Context);
}
-dontwarn com.google.firebase.**
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# Coroutines & Play Services Tasks
-dontwarn kotlinx.coroutines.**
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# R8 Full Mode fix: room-runtime (used internally by WorkManager) needs public <init>() on RoomDatabase subclasses
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class com.example.data.local.MasroufiDatabase { *; }
-keep class com.example.data.local.MasroufiDatabase_Impl { *; }
-keep class com.example.data.local.MasroufiDao_Impl { *; }
-keep class com.example.data.local.*Entity { *; }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.notifications.MasroufiNotificationWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.notifications.EveningReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.notifications.BankListenerHealthWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.notifications.RecurringAutoPostWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Explicit defense-in-depth keep rules for manifest-registered components
-keep class com.example.MasroufiApplication { public <init>(); }
-keep class com.example.MasroufiBackupAgent { public <init>(); }
-keep class com.example.notifications.BankNotificationListenerService { public <init>(); }
-keep class com.example.notifications.QuickCaptureBootReceiver { public <init>(); }
-keep class com.example.notifications.NotificationActionReceiver { public <init>(); }
-keep class com.example.widget.MasroufiAppWidget { public <init>(); }
-keep class com.example.widget.MasroufiQuickTileService { public <init>(); }
-keep class com.example.widget.MasroufiVoiceTileService { public <init>(); }
-keep class com.example.widget.MasroufiSafeTodayTileService { public <init>(); }
-keep class com.example.widget.WidgetConfigActivity { public <init>(); }
-keep class com.example.widget.QuickCaptureActivity { public <init>(); }
-keep class com.example.widget.AssistantEntryActivity { public <init>(); }

# R8 Full Mode fix: versionedparcelable consumer rule omits <init>()
-keep class * implements androidx.versionedparcelable.VersionedParcelable {
    <init>();
}

# SQLCipher for Android (targeted JNI bridge keep only)
-keep class net.zetetic.database.sqlcipher.SQLiteConnection { *; }
-keep class net.zetetic.database.sqlcipher.SQLiteDebug { *; }
-keep class net.zetetic.database.sqlcipher.SQLiteGlobal { *; }
-keep class net.zetetic.database.sqlcipher.SQLiteCustomFunction { *; }
-keep class net.zetetic.database.sqlcipher.SQLiteDatabaseHook { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# PDFBox-Android (targeted text extraction & font loading entry points instead of keeping unused graphics/forms APIs)
-keep class com.tom_roush.pdfbox.android.PDFBoxResourceLoader { *; }
-keep class com.tom_roush.pdfbox.pdmodel.PDDocument { *; }
-keep class com.tom_roush.pdfbox.text.PDFTextStripper { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { *; }
-keep class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { *; }
-keep class * extends com.tom_roush.pdfbox.contentstream.operator.OperatorProcessor { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# Bundled ML Kit Latin Text Recognition (rely on ML Kit AAR consumer rules + keep TextRegistrar)
-keep class com.google.mlkit.vision.text.latin.TextRecognizerOptions { *; }
-dontwarn com.google.mlkit.vision.text.**

# Phase 7B: Embedded Local LAN Companion (Ktor CIO + Foreground Service)
-keep class com.example.lan.LanCompanionService { public <init>(); }
-keep class io.ktor.server.cio.CIO { *; }
-keep class io.ktor.server.cio.CIOApplicationEngine { *; }
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
