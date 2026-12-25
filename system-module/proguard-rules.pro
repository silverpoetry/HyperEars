# LSPosed resolves the entry from META-INF/xposed/java_init.list.
-keep class dev.hyperears.hook.HookEntry { *; }

# Keep diagnostic names and signatures for reachable hooks and protocol classes.
-keep,allowshrinking class dev.hyperears.hook.** { *; }
-keep,allowshrinking class dev.hyperears.integration.** { *; }
