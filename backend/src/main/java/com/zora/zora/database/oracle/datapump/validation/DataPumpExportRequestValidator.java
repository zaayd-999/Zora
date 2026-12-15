package com.zora.zora.database.oracle.datapump.validation;

import com.zora.zora.database.oracle.datapump.dto.DataPumpExportRequest;
import com.zora.zora.database.oracle.datapump.enums.PumpMode;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.List;
import java.util.HashSet;

public class DataPumpExportRequestValidator
        implements ConstraintValidator<
                ValidDataPumpExportRequest,
                DataPumpExportRequest> {

    @Override
    public boolean isValid(
            DataPumpExportRequest request,
            ConstraintValidatorContext context) {

        if (request == null || request.mode() == null) {
            return true;
        }

        boolean valid = true;

        context.disableDefaultConstraintViolation();

        boolean schemas = hasElements(request.schemas());
        boolean tables = hasElements(request.tables());
        boolean tablespaces = hasElements(request.tablespaces());

        boolean validSelection = switch (request.mode()) {

            case FULL ->
                    !schemas && !tables && !tablespaces;

            case SCHEMA ->
                    schemas && !tables && !tablespaces;

            case TABLE ->
                    !schemas && tables && !tablespaces;

            case TABLESPACE, TRANSPORTABLE ->
                    !schemas && !tables && tablespaces;
        };

        if (!validSelection) {
            addViolation(
                    context,
                    "mode",
                    "Invalid object selection for "
                            + request.mode() + " mode"
            );

            valid = false;
        }

        if (hasDuplicates(request.schemas())) {
            addViolation(
                    context,
                    "schemas",
                    "Duplicate schemas are not allowed"
            );

            valid = false;
        }

        if (hasDuplicates(request.tables())) {
            addViolation(
                    context,
                    "tables",
                    "Duplicate tables are not allowed"
            );

            valid = false;
        }

        if (hasDuplicates(request.tablespaces())) {
            addViolation(
                    context,
                    "tablespaces",
                    "Duplicate tablespaces are not allowed"
            );

            valid = false;
        }

        // TRANSPORTABLE is not supported in Zora v1.
        if (request.mode() == PumpMode.TRANSPORTABLE) {
            addViolation(
                    context,
                    "mode",
                    "TRANSPORTABLE mode is not supported yet"
            );

            valid = false;
        }

        return valid;
    }

    private boolean hasElements(List<?> list) {
        return list != null && !list.isEmpty();
    }

    private boolean hasDuplicates(List<?> list) {
        return list != null
                && new HashSet<>(list).size() != list.size();
    }

    private void addViolation(
            ConstraintValidatorContext context,
            String field,
            String message) {

        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(field)
                .addConstraintViolation();
    }
}
