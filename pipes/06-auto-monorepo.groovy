// =============================================================================
// 06 — Monorepo: several apps in one repository
//
// Example repository layout:
//
//   shop/
//   ├── frontend/   package.json (react + vite)   -> app "frontend", image shop-frontend
//   ├── backend/    pom.xml (spring boot)         -> app "backend",  image shop-backend
//   └── worker/     requirements.txt (python)     -> app "worker",   image shop-worker
//
// No configuration is needed to FIND the apps: there is no project at the
// repo root, so discoverApps scans the sub-folders. Each app gets its own
// SonarQube project, reports, image and container.
//
// `overrides` gives each app its own deployment settings.
// =============================================================================
@Library('my-shared-lib@main') _

autoPipeline(
    git: [url: 'https://github.com/your-org/shop.git', branch: 'main'],

    overrides: [
        frontend: [domain: 'shop.example.com'],
        backend : [domain: 'api.shop.example.com', healthPath: '/actuator/health'],
        worker  : [deploy: false],          // build + scan + push, but don't deploy
    ],

    deploy: [
        enabled: true,
        host   : 'deploy@203.0.113.10',
    ],
)

// -----------------------------------------------------------------------------
// Auto-discovery not what you want? List the apps yourself:
//
// autoPipeline(
//     apps: [
//         [name: 'web', path: 'apps/web'],
//         [name: 'api', path: 'services/api'],
//         [name: 'docs', path: 'docs-site', type: 'docker'],   // force a type
//     ],
// )
// -----------------------------------------------------------------------------
