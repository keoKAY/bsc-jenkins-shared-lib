package org.bsc.devops

import com.cloudbees.groovy.cps.NonCPS

/**
 * Naming — small helpers that turn messy input (repo URLs, folder names,
 * branch names) into clean names Docker, SonarQube and Traefik accept.
 */
class Naming implements Serializable {

    /**
     * Docker image / container names must be lowercase and may only contain
     * letters, digits, '.', '_' and '-'.   "My_App (v2)" -> "my_app-v2"
     */
    @NonCPS
    static String sanitize(String raw) {
        if (!raw) return 'app'
        String s = raw.toLowerCase().replaceAll(/[^a-z0-9._-]+/, '-').replaceAll(/-{2,}/, '-')
        s = s.replaceAll(/^[-._]+/, '').replaceAll(/[-._]+$/, '')
        return s ?: 'app'
    }

    /**
     * Guess the project name.
     *   https://github.com/org/shop-api.git  -> shop-api
     *   git@github.com:org/shop-api.git      -> shop-api
     *   JOB_NAME "students/shop-api/main"    -> shop-api   (multibranch: folder/repo/branch)
     */
    @NonCPS
    static String repoName(String remoteUrl, String jobName) {
        if (remoteUrl?.trim()) {
            String last = remoteUrl.trim().replaceAll(/\/+$/, '').tokenize('/:').last()
            return sanitize(last.replaceAll(/\.git$/, ''))
        }
        if (jobName?.trim()) {
            List<String> parts = jobName.tokenize('/')
            // In a multibranch job the last part is the branch, so take the one before it.
            return sanitize(parts.size() > 1 ? parts[-2] : parts[-1])
        }
        return 'app'
    }

    /** "origin/main" -> "main";  "refs/heads/dev" -> "dev" */
    @NonCPS
    static String branch(String... candidates) {
        for (String c : candidates) {
            if (c?.trim() && c.trim() != 'HEAD') {
                return c.trim().replaceFirst(/^refs\/heads\//, '').replaceFirst(/^origin\//, '')
            }
        }
        return null
    }

    /** Joins an app folder and a file name without producing "./x" noise. */
    @NonCPS
    static String join(String dir, String file) {
        if (!dir || dir == '.') return file
        return dir.replaceAll(/\/+$/, '') + '/' + file
    }

    /** "apps/web" -> "web" */
    @NonCPS
    static String baseName(String path) {
        if (!path || path == '.') return null
        return path.replaceAll(/\/+$/, '').tokenize('/').last()
    }

    /** A plain-text table of the detected apps, printed after discovery. */
    @NonCPS
    static String summaryTable(List<Map> apps) {
        List<List<String>> rows = [['APP', 'PATH', 'TYPE', 'PORT', 'IMAGE', 'DOCKERFILE']]
        apps.each { a ->
            rows << [a.name, a.path, a.type, String.valueOf(a.port), a.imageName, String.valueOf(a.dockerfile ?: '-')].collect { String.valueOf(it) }
        }
        List<Integer> widths = (0..<rows[0].size()).collect { i -> rows.collect { it[i].length() }.max() }
        return rows.collect { row ->
            (0..<row.size()).collect { i -> row[i].padRight(widths[i]) }.join('  ')
        }.join('\n')
    }
}
