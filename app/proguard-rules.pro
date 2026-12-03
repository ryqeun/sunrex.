# R8 rules for the release build. Libraries (Room, Compose, coroutines, AndroidX) ship their own rules, and
# everything named in the manifest (activities, services, receivers, the backup agent) is kept automatically.
# Add a rule here only with a comment saying which e2e failure needed it.

# Readable stack traces in the event log and in crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
