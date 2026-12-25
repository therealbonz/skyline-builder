# Release Signing & VPS Auto-Deploy Guide

Skyline Builder's GitHub Actions workflow (`.github/workflows/build-apk.yml`) automatically runs unit tests, builds the APK, and publishes the `latest` GitHub Release. It also supports **signed release APKs** and **automatic VPS deployment** once you add your repository secrets in:

**GitHub → Settings → Secrets and variables → Actions → New repository secret**

## 1. Signed Release APK (Recommended)

Generate a release keystore once on your computer (never commit the `.jks` file):

```bash
keytool -genkeypair -v -keystore skyline-release.jks -alias skyline \
  -keyalg RSA -keysize 2048 -validity 10000
```

Encode it as base64:

```bash
# Linux / macOS
base64 -w 0 skyline-release.jks > keystore.b64   # (macOS: base64 -i skyline-release.jks)
```

Add these 4 GitHub Actions secrets:

| Secret Name | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Contents of `keystore.b64` |
| `ANDROID_KEYSTORE_PASSWORD` | Your keystore password |
| `ANDROID_KEY_ALIAS` | `skyline` (or the alias you chose) |
| `ANDROID_KEY_PASSWORD` | Your key password |

Once set, every push to `main` produces a properly signed `SkylineBuilder-release.apk`.

## 2. Automatic VPS Deployment

Generate a dedicated deploy SSH key (no passphrase) and add the public key (`~/.ssh/skyline_deploy.pub`) to `~/.ssh/authorized_keys` on your VPS (`162.35.101.183`):

```bash
ssh-keygen -t ed25519 -f ~/.ssh/skyline_deploy -N "" -C "github-actions-skyline"
```

Add these GitHub Actions secrets:

| Secret Name | Required | Example |
|---|---|---|
| `VPS_HOST` | Yes | `162.35.101.183` |
| `VPS_USER` | Yes | `ubuntu` or your deploy user |
| `VPS_SSH_KEY` | Yes | Private key contents (`~/.ssh/skyline_deploy`) |
| `VPS_PORT` | No | `22` (default) |
| `VPS_DEPLOY_PATH` | No | `/var/www/skyline-apk` (default) |

On every push to `main`, CI uploads the newest APK to `${VPS_DEPLOY_PATH}/SkylineBuilder.apk`. Serve that directory via nginx or a quick HTTP server so your download link stays permanently up to date.
