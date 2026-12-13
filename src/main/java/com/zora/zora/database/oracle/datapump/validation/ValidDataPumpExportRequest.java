package com.zora.zora.database.oracle.datapump.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = DataPumpExportRequestValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDataPumpExportRequest {
    String message() default "Invalid Data Pump export request";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
