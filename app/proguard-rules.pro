# Project-specific R8 rules. None are needed so far: the defaults of proguard-android-optimize.txt and the
# rules that the libraries ship cover what is used by reflection. Checked in WP-10.2 against the rules in
# the libraries' AARs and JARs:
# - kotlinx.serialization 1.9.0 (META-INF/com.android.tools/r8/): keeps the serializers and companions of
#   every @Serializable class, including the type-safe navigation routes and the sync and export formats.
# - Room 2.8.5: keeps every RoomDatabase subclass with its constructor, so AppDatabase_Impl is found by name.
# - WorkManager 2.12.0: keeps the names and constructors of all ListenableWorker subclasses, which it stores
#   by class name in its own database (the reminders and the daily sync survive an update).
# - Navigation 2.9.8, CameraX, Media3 and Coil bring their own rules.
# The application class, the backup agent and the FileProvider are named in the manifest, which AAPT turns
# into keep rules. Enum names written to the database or to files come from Enum.name, which R8 keeps.
# Resources looked up by name are kept by res/raw/keep.xml (resource shrinking).
