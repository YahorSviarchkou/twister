package com.twister.workflow.shared;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marks the handler of one use case: one command record, one handler, one transaction. New behaviour adds a handler
 * instead of growing an existing one (see {@code .claude/rules/architecture.md}).
 *
 * <p>A query that never writes marks its {@code handle} {@code @Transactional(readOnly = true)}: on SQLite the desktop
 * runs read-write transactions one at a time, and read-only ones do not wait for them.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Service
@Transactional
public @interface UseCase {}
