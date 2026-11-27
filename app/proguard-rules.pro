# R8 keep rules for the release build. Libraries that ship their own rules (Retrofit,
# kotlinx-serialization, Tink, Room, Hilt, WorkManager, Coil, SQLCipher) need nothing here.

# Readable crash stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
