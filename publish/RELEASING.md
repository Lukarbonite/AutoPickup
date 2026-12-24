# Publishing a release

1. Set `mod_version` in `gradle.properties` and the same `version` in `horizon/horizon-mod.toml`, `horizon/Cargo.toml`
   and `horizon/Cargo.lock` (under `mod-autopickup`), commit and push. CI fails if they differ.
2. Optional: run the **release** workflow from the Actions tab. By hand it is a practice run that uploads nothing.
3. Publish a GitHub release whose tag is exactly the `mod_version`. Its description becomes the changelog.

The workflow then builds every jar, attaches them to the release and uploads them to Modrinth and CurseForge.
It also attaches the Horizon port (`autopickup-horizon-<version>.hmod`), which goes to neither site.
Do not attach files by hand. A release marked as a pre-release is uploaded as a beta.

If an upload fails, open the workflow run and choose **Re-run failed jobs**. If CurseForge was the one that
failed, first check that the file is not already there.

## Horizon

Horizon's mod list is updated by hand: once the release is out, open a pull request to
[horizon-mods](https://github.com/horizon-rust/horizon-mods) with the new version, the attached file's name and its
SHA-256. Do not replace the attached file afterwards, or its hash no longer matches.

To move to a newer Horizon, run `cargo horizon-mod update` in `horizon/`. CI picks the new commit up from there.

## Adding a Minecraft version

Add a line per loader to `targets.json`. `minecraft` is the end of the jar's name, and `gameVersions` is every
version it supports. The workflow stops before uploading if a jar is missing from the list.

## One-time setup

Repository secrets (Settings > Secrets and variables > Actions):

- `MODRINTH_TOKEN`: a Modrinth personal access token with the scopes "Create versions" and "Read projects"
- `CURSEFORGE_TOKEN`: a CurseForge author API token
