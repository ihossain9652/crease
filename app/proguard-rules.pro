# Engine and storage use plain classes and org.json; nothing reflective.
-dontwarn org.jetbrains.annotations.**
# Credential Manager loads its Play Services provider reflectively
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
