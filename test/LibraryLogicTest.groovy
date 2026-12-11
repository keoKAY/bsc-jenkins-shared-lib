/**
 * Unit tests for the pure-Groovy logic in src/org/bsc/devops.
 *
 * These classes never call Jenkins steps, so we can test them with plain
 * Groovy: no Jenkins, no plugins, runs in seconds.
 *
 * Run:  ./test/run-tests.sh
 */
import org.bsc.devops.*

int passed = 0
List<String> failures = []

def check = { String name, boolean condition, Object detail = null ->
    if (condition) {
        passed++
    } else {
        failures << "${name}${detail != null ? ' -> got: ' + detail : ''}"
    }
}

// ----------------------------------------------------------------- ProjectDetector
def detect = { List files, Map contents = [:], Map extra = [:] ->
    ProjectDetector.detect([files: files, contents: contents] + extra)
}

def r = detect(['pom.xml'], ['pom.xml': '<properties><java.version>21</java.version></properties>'])
check('maven -> spring-maven', r.type == 'spring-maven', r.type)
check('maven java version', r.javaVersion == '21', r.javaVersion)

r = detect(['pom.xml'], ['pom.xml': '<maven.compiler.target>1.8</maven.compiler.target>'])
check('maven 1.8 -> 8', r.javaVersion == '8', r.javaVersion)

r = detect(['build.gradle', 'gradlew'], ['build.gradle': 'java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }'])
check('gradle -> spring-gradle', r.type == 'spring-gradle', r.type)
check('gradle toolchain version', r.javaVersion == '21', r.javaVersion)
check('gradle wrapper', r.hasWrapper == true)

r = detect(['build.gradle.kts'], ['build.gradle.kts': 'java.sourceCompatibility = JavaVersion.VERSION_17'])
check('gradle kts version', r.type == 'spring-gradle' && r.javaVersion == '17', r)

r = detect(['package.json', 'package-lock.json'], ['package.json': '{"dependencies":{"next":"14","react":"18"}}'])
check('next -> nextjs', r.type == 'nextjs', r.type)
check('npm lockfile', r.packageManager == 'npm' && r.hasLockfile)

r = detect(['package.json', 'yarn.lock'], ['package.json': '{"dependencies":{"react":"18"},"devDependencies":{"vite":"5"}}'])
check('react+vite -> react', r.type == 'react', r.type)
check('vite build dir = dist', r.buildDir == 'dist', r.buildDir)
check('yarn detected', r.packageManager == 'yarn', r.packageManager)

r = detect(['package.json'], ['package.json': '{"dependencies":{"react":"18","react-scripts":"5"},"engines":{"node":">=20.1"}}'])
check('CRA -> react build', r.type == 'react' && r.buildDir == 'build', r)
check('engines node 20', r.nodeVersion == '20', r.nodeVersion)
check('no lockfile', r.hasLockfile == false)

r = detect(['package.json'], ['package.json': '{"dependencies":{"express":"4"},"scripts":{"start":"node index.js"}}'])
check('express -> node', r.type == 'node', r.type)
check('default node version', r.nodeVersion == '22', r.nodeVersion)

r = detect(['package.json'], ['package.json': '{"private":true,"workspaces":["apps/*"]}'])
check('workspace root flagged', r.isWorkspaceRoot == true, r)

r = detect(['package.json'], ['package.json': 'this is not json'])
check('broken package.json -> node', r.type == 'node', r.type)

r = detect(['requirements.txt', 'manage.py'], ['requirements.txt': 'Django==5.0'], [djangoWsgiModule: 'mysite.wsgi'])
check('django', r.type == 'python' && r.framework == 'django', r)
check('django start cmd', r.startCommand == 'gunicorn --bind 0.0.0.0:8000 mysite.wsgi', r.startCommand)

r = detect(['requirements.txt', 'app/main.py'], ['requirements.txt': 'fastapi\nuvicorn'])
check('fastapi app.main', r.startCommand == 'uvicorn app.main:app --host 0.0.0.0 --port 8000', r.startCommand)

r = detect(['pyproject.toml', 'app.py'], ['pyproject.toml': 'dependencies = ["Flask>=3"]'])
check('flask via pyproject', r.framework == 'flask' && r.startCommand == 'gunicorn --bind 0.0.0.0:8000 app:app', r)

r = detect(['Dockerfile'], ['Dockerfile': 'FROM nginx\nEXPOSE 8081\n'])
check('dockerfile only -> docker', r.type == 'docker', r.type)
check('EXPOSE read', r.exposedPort == 8081, r.exposedPort)

r = detect(['README.md'])
check('nothing -> null', r.type == null, r.type)

// ----------------------------------------------------------------- MonorepoScanner
def roots = MonorepoScanner.selectAppRoots([
    './frontend/package.json',
    './backend/pom.xml',
    './backend/module-a/pom.xml',
    './backend/Dockerfile',
    './services/api/requirements.txt',
    './services/api/Dockerfile',
    '',
])
check('monorepo roots', roots == ['backend', 'frontend', 'services/api'], roots)
check('root ignored', MonorepoScanner.selectAppRoots(['./package.json']) == [], MonorepoScanner.selectAppRoots(['./package.json']))
check('find command', MonorepoScanner.findCommand(3).startsWith('find . -mindepth 2 -maxdepth 3'), MonorepoScanner.findCommand(3))

// ----------------------------------------------------------------- Naming
check('sanitize', Naming.sanitize('My_App (v2)') == 'my_app-v2', Naming.sanitize('My_App (v2)'))
check('sanitize empty', Naming.sanitize('') == 'app')
check('repo https', Naming.repoName('https://github.com/org/Shop-API.git', null) == 'shop-api')
check('repo ssh', Naming.repoName('git@github.com:org/shop-api.git', null) == 'shop-api')
check('repo from multibranch job', Naming.repoName('', 'students/shop-api/main') == 'shop-api')
check('repo from job', Naming.repoName(null, 'shop') == 'shop')
check('branch origin/', Naming.branch(null, 'origin/main') == 'main')
check('branch HEAD skipped', Naming.branch('HEAD', 'refs/heads/dev') == 'dev')
check('branch none', Naming.branch(null, null) == null)
check('join root', Naming.join('.', 'pom.xml') == 'pom.xml')
check('join dir', Naming.join('apps/web/', 'package.json') == 'apps/web/package.json')
String table = Naming.summaryTable([[name: 'web', path: 'web', type: 'react', port: 80, imageName: 'shop-web', dockerfile: 'web/Dockerfile']])
check('summary table', table.readLines().size() == 2 && table.contains('shop-web'), table)

// ----------------------------------------------------------------- PipelineConfig
Map cfg = PipelineConfig.build([deploy: [enabled: true, host: 'deploy@1.2.3.4'], registry: [namespace: 'me']])
check('merge keeps defaults', cfg.deploy.method == 'run' && cfg.deploy.network == 'traefik', cfg.deploy)
check('merge applies override', cfg.deploy.host == 'deploy@1.2.3.4' && cfg.registry.namespace == 'me')
check('merge keeps nested default', cfg.deploy.healthCheck.retries == 12)
check('defaults untouched', PipelineConfig.defaults().deploy.enabled == false)
check('valid config', PipelineConfig.validate(cfg).isEmpty(), PipelineConfig.validate(cfg))
check('deploy needs registry',
      PipelineConfig.validate(PipelineConfig.build([deploy: [enabled: true], registry: [enabled: false]])).size() == 1)
check('bad method', PipelineConfig.validate(PipelineConfig.build([deploy: [enabled: true, method: 'k8s']])).size() == 1)
check('apps need path', PipelineConfig.validate(PipelineConfig.build([apps: [[name: 'x']]])).size() == 1)

// ----------------------------------------------------------------- DeployFiles
Map deploy = PipelineConfig.defaults().deploy
List labels = DeployFiles.traefikLabels('Shop Web', 'shop.example.com', 80, deploy)
check('traefik labels', labels.contains('traefik.http.routers.shop-web.rule=Host(`shop.example.com`)'), labels)
check('traefik network label', labels.contains('traefik.docker.network=traefik'), labels)
check('traefik port', labels.contains('traefik.http.services.shop-web.loadbalancer.server.port=80'), labels)
check('no tls by default', !labels.any { it.contains('tls') }, labels)
Map tlsDeploy = PipelineConfig.deepMerge(deploy, [traefik: [entrypoint: 'websecure', certResolver: 'le']])
labels = DeployFiles.traefikLabels('shop', 'shop.example.com', 80, tlsDeploy)
check('tls labels', labels.contains('traefik.http.routers.shop.tls.certresolver=le') && labels.contains('traefik.http.routers.shop.entrypoints=websecure'), labels)
check('no domain -> no labels', DeployFiles.traefikLabels('shop', null, 80, deploy).isEmpty())
check('env file', DeployFiles.envFile([A: 1, B: 'x y']) == 'A=1\nB=x y\n', DeployFiles.envFile([A: 1, B: 'x y']))
check('metadata labels', DeployFiles.metadataLabels([app: 'web', build: null]) == ['bsc.devops.app=web'])
String compose = DeployFiles.composeFile('shop', ['traefik.enable=true'], 8080, 80, 'traefik')
check('compose image var', compose.contains('image: ${IMAGE}'), compose)
check('compose port', compose.contains('"8080:80"'), compose)
check('compose external network', compose.contains('external: true') && compose.contains('name: traefik'), compose)

// ----------------------------------------------------------------- ProjectTypes
check('types have ports', ProjectTypes.ids().every { ProjectTypes.get(it).port > 0 })
def copy = ProjectTypes.get('react'); copy.port = 1
check('get returns copy', ProjectTypes.get('react').port == 80)
boolean threw = false
try { ProjectTypes.get('cobol') } catch (IllegalArgumentException e) { threw = true }
check('unknown type throws', threw)

// ----------------------------------------------------------------- templates exist
File resources = new File(System.getProperty('lib.root', '.'), 'resources/docker')
ProjectTypes.ids().each { id ->
    String template = ProjectTypes.get(id).template
    if (template) check("template ${template} exists", new File(resources, template).exists())
}

// ----------------------------------------------------------------- report
println "\n${passed} passed, ${failures.size()} failed"
failures.each { println "  ✗ ${it}" }
if (failures) System.exit(1)
