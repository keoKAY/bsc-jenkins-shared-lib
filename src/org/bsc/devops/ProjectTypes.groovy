package org.bsc.devops

import com.cloudbees.groovy.cps.NonCPS

/**
 * ProjectTypes — the catalogue of every stack the library understands.
 *
 * Every other part of the library looks things up here instead of hard-coding
 * "if react then port 80". Each entry says:
 *
 *   label    : human readable name printed in the build log
 *   template : Dockerfile template in resources/docker/ used when the app has
 *              no Dockerfile of its own (null = the app MUST bring one)
 *   port     : port the container listens on (health checks + Traefik)
 *   language : how SonarQube / Dependency-Check / prepareSources treat the code
 *
 * TEACHING NOTE
 *   To support a new stack you touch three places:
 *     1. add an entry here
 *     2. add a detection rule in ProjectDetector
 *     3. add a template in resources/docker/
 *   See docs/03-project-detection.md, "Adding a new project type".
 */
class ProjectTypes implements Serializable {

    static final Map<String, Map> ALL = [
        'nextjs'       : [label: 'Next.js',                 template: 'nextjs.Dockerfile',        port: 3000, language: 'javascript'],
        'react'        : [label: 'React (static, nginx)',   template: 'react.Dockerfile',         port: 80,   language: 'javascript'],
        'node'         : [label: 'Node.js',                 template: 'node.Dockerfile',          port: 3000, language: 'javascript'],
        'spring-maven' : [label: 'Spring Boot (Maven)',     template: 'spring-maven.Dockerfile',  port: 8080, language: 'java'],
        'spring-gradle': [label: 'Spring Boot (Gradle)',    template: 'spring-gradle.Dockerfile', port: 8080, language: 'java'],
        'python'       : [label: 'Python',                  template: 'python.Dockerfile',        port: 8000, language: 'python'],
        'docker'       : [label: 'Generic Docker',          template: null,                       port: 80,   language: 'generic'],
    ]

    /** Returns a COPY of the type definition so callers can't change the catalogue by accident. */
    @NonCPS
    static Map get(String id) {
        Map definition = ALL[id]
        if (definition == null) {
            throw new IllegalArgumentException("Unknown project type '${id}'. Known types: ${ALL.keySet().join(', ')}")
        }
        return new LinkedHashMap(definition)
    }

    @NonCPS
    static List<String> ids() {
        return new ArrayList<String>(ALL.keySet())
    }
}
