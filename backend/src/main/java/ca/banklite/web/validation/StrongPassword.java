package ca.banklite.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/** Custom Bean Validation rule: put {@code @StrongPassword} on a field and Spring checks it automatically. */
@Documented
@Constraint(validatedBy = StrongPasswordValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface StrongPassword {
    String message() default "Password does not meet the password rules";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
