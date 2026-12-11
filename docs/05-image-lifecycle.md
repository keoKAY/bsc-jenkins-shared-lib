# 05 · Image lifecycle: build, scan, tag, SBOM, push

```
dockerBuild ──► trivyScan ──► generateSbom ──► imagePush ──► (deploy) ──► post: remove local image
 shop:42-a1b2c3d                                docker.io/me/shop:42-a1b2c3d
                                                docker.io/me/shop:latest   (main/master only)
```

## Build: [vars/dockerBuild.groovy](../vars/dockerBuild.groovy)

```groovy
dockerBuild(
    imageName : 'shop-frontend',
    tag       : '42-a1b2c3d',
    dockerfile: 'frontend/Dockerfile.generated',
    context   : 'frontend',                         // build context = the app folder
    buildArgs : [NODE_VERSION: '22', BUILD_DIR: 'dist'],
    labels    : ['org.opencontainers.image.revision': '<full git sha>'],
)
```

`autoPipeline` adds standard **OCI labels** to every image. They let you trace any running container back to its exact commit:

```bash
docker inspect -f '{{json .Config.Labels}}' docker.io/me/shop-frontend:42-a1b2c3d
# {"org.opencontainers.image.revision":"a1b2c3d4...","org.opencontainers.image.source":"https://github.com/...", ...}
```

The original form, `dockerBuild(imageName: 'x', dockerfile: 'demo.Dockerfile', template: 'react.Dockerfile')`, still works.

## Tagging strategy

| Tag | Example | When | Use it for |
|---|---|---|---|
| `<build>-<sha>` | `42-a1b2c3d` | every build | **deployments**: unique, never reused, traceable to a commit and a build |
| `latest` | `latest` | builds of `main` / `master` (`registry.latestBranches`) | humans doing `docker run` quickly. **Never deploy `latest`** |

Why not just `latest`? Because "which version is running?" must have an answer, and rollback needs the previous *exact* image. The deploy step always uses the unique tag.

Set your own tag with `image: [tag: "1.4.${env.BUILD_NUMBER}"]`.

## SBOM: [vars/generateSbom.groovy](../vars/generateSbom.groovy)

A **Software Bill of Materials** lists every component inside the image, with versions.

- Format: CycloneDX JSON (default) or `sbom: [format: 'spdx-json']`
- Location: `reports/<app>/sbom.cdx.json` in *Build Artifacts*

Why keep one? Say a new critical CVE is announced in `libwebp` next month. With SBOMs you can search all of them (`grep libwebp reports/*/sbom.cdx.json`) and know which images are affected, without rebuilding or rescanning anything.

## Push: [vars/imagePush.groovy](../vars/imagePush.groovy)

```
local image      shop-frontend:42-a1b2c3d
   │  docker tag
   ▼
registry image   docker.io/<namespace>/shop-frontend:42-a1b2c3d
```

- `registry.url`: `docker.io` (Docker Hub), or your own registry, such as `harbor.example.com` or `ghcr.io`.
- `registry.namespace`: defaults to the username in the `DOCKERHUB` credential.
- Private registry example:
  ```groovy
  registry: [url: 'harbor.example.com', namespace: 'bsc', credentialsId: 'HARBOR']
  ```

## Cleanup

Agents fill up their disks with images quickly. In `post { always { } }`, `autoPipeline` removes every image it built, by image **ID**, so all of its tags go at once. To keep them for debugging: `cleanup: [removeLocalImages: false]`.

## Exercises

1. Pull an image your pipeline pushed and find the git commit it was built from, using only `docker inspect`.
2. Push to a second registry: what would you add to `autoPipeline` to push the same image to `ghcr.io` too?
3. Open an SBOM and count the npm packages in it. Compare with `npm ls --all | wc -l`.
