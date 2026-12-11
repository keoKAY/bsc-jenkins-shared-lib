package com.cloudbees.groovy.cps

import java.lang.annotation.ElementType
import java.lang.annotation.Retention
import java.lang.annotation.RetentionPolicy
import java.lang.annotation.Target

/**
 * Stand-in for Jenkins' @NonCPS annotation so the library's src/ classes
 * compile and run outside Jenkins (in test/run-tests.sh).
 * Inside Jenkins the real annotation is used; this file is never loaded there.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target([ElementType.METHOD, ElementType.CONSTRUCTOR])
@interface NonCPS {}
