package kr.haedal.website.ondal.authorization;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminOnly {
    enum Scope { ONDAL_OPERATIONS, ONDAL_TECHNICAL }
    Scope value() default Scope.ONDAL_OPERATIONS;
}
