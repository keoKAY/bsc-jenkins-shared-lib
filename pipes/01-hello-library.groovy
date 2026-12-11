// =============================================================================
// 01 — Hello, shared library
//
// The smallest possible use of the library:
//   @Library("<name>@<branch>") _   loads the library configured in
//                                   Manage Jenkins > System > Global Pipeline Libraries
//   helloWorld()                    calls vars/helloWorld.groovy
// =============================================================================
@Library("my-shared-lib@main") _
pipeline {
    agent any
    stages {
        stage('Test Function') {
            steps {
                script{
                    helloWorld()
                }
            }
        }
    }
}
