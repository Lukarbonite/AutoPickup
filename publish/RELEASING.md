# Publishing a release

1. Set `mod_version` in `gradle.properties`, commit and push.
2. Optional: run the **release** workflow from the Actions tab. By hand it is a practice run that uploads nothing.
3. Publish a GitHub release whose tag is exactly the `mod_version`. Its description becomes the changelog.

The workflow then builds every jar, attaches them to the release and uploads them to Modrinth and CurseForge.
Do not attach jars by hand. A release marked as a pre-release is uploaded as a beta.

If an upload fails, open the workflow run and choose **Re-run failed jobs**. If CurseForge was the one that
failed, first check that the file is not already there.

## Adding a Minecraft version

Add a line per loader to `targets.json`. `minecraft` is the end of the jar's name, and `gameVersions` is every
version it supports. The workflow stops before uploading if a jar is missing from the list.

## One-time setup

Repository secrets (Settings > Secrets and variables > Actions):

- `MODRINTH_TOKEN`: a Modrinth personal access token with the scopes "Create versions" and "Read projects"
- `CURSEFORGE_TOKEN`: a CurseForge author API token
