package se.havochvatten.symphony.appconfig;

import jakarta.interceptor.InterceptorBinding;

import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Calls into the annotated bean (or method) run one at a time per bean class, and wait at most 5 seconds for their
 * turn. This is what {@code @Lock(WRITE)} with the default access timeout gave the EJB singletons. Like every
 * interceptor binding it only applies to calls that come from another bean, never to calls on {@code this}.
 */
@InterceptorBinding
@Inherited
@Target({TYPE, METHOD})
@Retention(RUNTIME)
public @interface SerializedAccess {
}
