package com.gbetton.ramonage.feature.auth

import com.gbetton.ramonage.feature.instance.InstanceProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Import

/** Applies the security rules of the app to a `@WebMvcTest`, which does not load them on its own. */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
@Import(SecurityConfig::class, AdminOidcUserService::class, AdminDirectory::class, SignInFailureHandler::class)
@EnableConfigurationProperties(InstanceProperties::class)
annotation class WithAppSecurity
