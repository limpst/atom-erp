package com.atomeng.common.identity.authz

import kotlin.reflect.KClass

/**
 * 메서드 권한 선언 (설계 8.3-2). 예: `@RequirePermission(value = "core:project:read", projectIdParam = "id")`
 *
 * **실패하는 쪽으로 닫힘 (보안 검토 CMN-05).** 호출자의 범위가 ALL 이 아니면(PROJECT · CLIENT · SELF)
 * 아래 셋 중 하나로 범위를 판정할 수 있어야 한다. 하나도 없으면 aspect 가 403 CORE-403-002 로 거부한다.
 * 1. [projectIdParam] — 프로젝트 id 파라미터(UUID)
 * 2. [scopeResolver] + [resourceParam] — 자원 id → 프로젝트 · 소유 직원 · 고객사 해석기
 * 3. [scopeCheckedInService] = true — 서비스가 행을 읽은 뒤 직접 범위를 검사한다는 명시 표식
 *
 * `PermissionScopeDeclarationTest` 가 non-ALL 권한을 쓰는 모든 컨트롤러 메서드가 셋 중 하나를 선언했는지 검사한다.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequirePermission(
    /** {module}:{resource}:{action} */
    val value: String,
    /** scope=PROJECT/CLIENT 일 때 프로젝트 소속을 검사할 메서드 파라미터 이름(UUID). */
    val projectIdParam: String = "",
    /** 자원 id 를 범위 판정 대상(프로젝트 · 소유자 · 고객사)으로 바꾸는 해석기 bean 타입. */
    val scopeResolver: KClass<out ScopeResolver> = ScopeResolver.None::class,
    /** [scopeResolver] 에 넘길 메서드 파라미터 이름. */
    val resourceParam: String = "",
    /** true 면 aspect 는 역할만 보고, 행 수준 범위 검사는 서비스(…Access)가 한다. */
    val scopeCheckedInService: Boolean = false,
)
