# R8 rules for the release build.
#
# Keep this file empty for as long as possible. Most "fixes" added here are
# really symptoms of reflection that should be replaced with a compile-time
# alternative. Every rule below must say why it exists.

# kotlinx.serialization keeps its own generated serializers via the plugin's
# embedded rules — nothing needed here.

# Uncomment while debugging a release-only crash, then remove:
# -dontobfuscate
# -keepattributes SourceFile,LineNumberTable
