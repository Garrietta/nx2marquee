# The fork's signing key

`nx2marquee.p12` signs every build of this fork (`com.nx.arm.marquee`), so each build installs over the one
before it. It is a PKCS#12 keystore (alias `nx2marquee`, RSA 4096, valid to 2126) whose private key is
encrypted with PBKDF2 + AES-256 under a random password. The password is **not** in the repository: CI reads
it from the repository secret `NX2A_KEYSTORE_PASSWORD` (`.github/workflows/android-apk.yml`), and
`android/app/build.gradle.kts` signs with the machine's debug key when it is not set.

Keep the password somewhere safe: without it no later build can be signed with this key, and an APK signed
with another key cannot be installed over this one.
