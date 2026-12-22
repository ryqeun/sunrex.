# Security

Sunrex has no internet permission, no accounts and no analytics: it sends nothing anywhere. Android's own backup may copy
your alarm list to your own Google account.

**Found a problem?** Please don't post details in a public issue. Use the **Security** tab of this repository →
**Report a vulnerability**. If that button isn't there, open an issue that only says you have a security report, without the
details, and you will get a private way to send it.

Only the newest version is supported. Fixes ship in the next release.

What is checked on every push: secrets in the whole git history (gitleaks), known holes in the libraries that ship
(OSV-Scanner), a byte-identical rebuild of the release APK, and that the APK asks for no new permission.
