# Installation

keycloak-config-cli is an executable JAR. You need **Java 25** or higher, and a **Keycloak 26.x** server whose admin API you can reach (every change is built and tested against Keycloak 26.5.3, see [Compatibility with Keycloak](../../README.md#compatibility-with-keycloak)).

## Download the JAR

Download `keycloak-config-cli-<version>.jar` from the [releases page](https://github.com/doriangrelu/keycloak-config-cli/releases) (release candidates such as `7.0.0-rc.1` are marked as pre-releases), and run it with `java -jar keycloak-config-cli-<version>.jar`.

### Verify the download (optional)

From 7.0.0-rc.4 on, each release also holds `keycloak-config-cli-<version>.jar.sha256`, and the JAR has a build provenance attestation: a signature, made by the release workflow of the repository with [Sigstore](https://www.sigstore.dev/), that proves which workflow, commit and tag built it. No key is kept by anyone.

Check that the download is complete, with the checksum file in the same folder:

```bash
sha256sum -c keycloak-config-cli-<version>.jar.sha256           # Linux
shasum -a 256 -c keycloak-config-cli-<version>.jar.sha256       # macOS
```

```powershell
# Windows: compare with the first word of the .sha256 file
(Get-FileHash keycloak-config-cli-<version>.jar -Algorithm SHA256).Hash
```

Check where it comes from, with the [GitHub CLI](https://cli.github.com/):

```bash
gh attestation verify keycloak-config-cli-<version>.jar --repo doriangrelu/keycloak-config-cli
```

The command succeeds only for a JAR built by the release workflow of this repository. The attestation proves where the JAR comes from, not that its code is free of defects.

## Or build it

```bash
git clone https://github.com/doriangrelu/keycloak-config-cli.git
cd keycloak-config-cli
./mvnw clean package -DskipTests     # gives target/keycloak-config-cli.jar
```

keycloak-config-cli is an executable Spring Boot application, not a library: it is not published as a Maven dependency.

## Or run it with Docker

No container image is published for now: build one from the JAR with the `Dockerfile` of the [README](../../README.md#docker), then mount your files:

```bash
docker build -t keycloak-config-cli .
docker run --rm \
  -e KEYCLOAK_URL=http://keycloak.example.org:8080 \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD \
  -e IMPORT_FILES_LOCATIONS='/config/*' \
  -v "$(pwd)/realms/shop:/config:ro" \
  keycloak-config-cli
```

`-e KEYCLOAK_PASSWORD` without a value passes the variable of your own shell. Add `-it` to run the interactive [shell](shell-basics.md) in a container.

## Next

[Your First Import](first-import.md): a local Keycloak, one realm file, a dry run and an import.
