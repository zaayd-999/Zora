package com.zora.zora.database.oracle.datapump.validation;

import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Objects;

public class DataPumpImportRequestValidator
        implements ConstraintValidator<
                ValidDataPumpImportRequest,
                DataPumpImportRequest> {

    @Override
    public boolean isValid(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        if (request == null) {
            return true;
        }

        context.disableDefaultConstraintViolation();

        boolean valid = true;

        valid &= validateMode(request, context);
        valid &= validateDuplicates(request, context);
        valid &= validateContent(request, context);
        valid &= validateSchemaRemaps(request, context);
        valid &= validateTablespaceRemaps(request, context);
        valid &= validateTableRemaps(request, context);

        return valid;
    }

    private boolean validateMode(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        if (request.mode() == null) {
            return true;
        }

        if (request.mode() == PumpMode.TRANSPORTABLE) {
            return reject(
                    context,
                    "mode",
                    "TRANSPORTABLE mode is not supported yet"
            );
        }

        boolean schemas = hasElements(request.schemas());
        boolean tables = hasElements(request.tables());
        boolean tablespaces = hasElements(request.tablespaces());

        boolean valid = switch (request.mode()) {

            case FULL ->
                    !schemas && !tables && !tablespaces;

            case SCHEMA ->
                    schemas && !tables && !tablespaces;

            case TABLE ->
                    !schemas && tables && !tablespaces;

            case TABLESPACE ->
                    !schemas && !tables && tablespaces;

            case TRANSPORTABLE -> false;
        };

        if (!valid) {
            return reject(
                    context,
                    "mode",
                    "Invalid object selection for "
                            + request.mode() + " mode"
            );
        }

        return true;
    }

    private boolean validateDuplicates(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        boolean valid = true;

        if (hasDuplicates(request.dumpFiles())) {
            valid &= reject(
                    context,
                    "dumpFiles",
                    "Duplicate dump files are not allowed"
            );
        }

        if (hasDuplicates(request.schemas())) {
            valid &= reject(
                    context,
                    "schemas",
                    "Duplicate schemas are not allowed"
            );
        }

        if (hasDuplicates(request.tables())) {
            valid &= reject(
                    context,
                    "tables",
                    "Duplicate tables are not allowed"
            );
        }

        if (hasDuplicates(request.tablespaces())) {
            valid &= reject(
                    context,
                    "tablespaces",
                    "Duplicate tablespaces are not allowed"
            );
        }

        return valid;
    }

    private boolean validateContent(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        if (request.content() == null
                || request.tableExistsAction() == null) {
            return true;
        }

        PumpContent content = request.content();

        TableExistsAction action =
                request.tableExistsAction();

        if (content == PumpContent.DATA_ONLY
                && (action == TableExistsAction.SKIP
                || action == TableExistsAction.REPLACE)) {

            return reject(
                    context,
                    "tableExistsAction",
                    action + " is incompatible with DATA_ONLY"
            );
        }

        if (content == PumpContent.METADATA_ONLY
                && (action == TableExistsAction.APPEND
                || action == TableExistsAction.TRUNCATE)) {

            return reject(
                    context,
                    "tableExistsAction",
                    action + " is incompatible with METADATA_ONLY"
            );
        }

        return true;
    }

    private boolean validateSchemaRemaps(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        if (!hasElements(request.schemaRemaps())) {
            return true;
        }

        Set<String> sources = new HashSet<>();

        boolean valid = true;

        for (SchemaRemap remap : request.schemaRemaps()) {

            if (remap == null
                    || remap.source() == null
                    || remap.target() == null) {
                continue;
            }

            if (Objects.equals(
                    remap.source(), remap.target())) {

                valid &= reject(
                        context,
                        "schemaRemaps",
                        "Source and target schemas must differ: "
                                + remap.source()
                );
            }

            if (!sources.add(remap.source())) {

                valid &= reject(
                        context,
                        "schemaRemaps",
                        "Multiple remaps for schema: "
                                + remap.source()
                );
            }
        }

        return valid;
    }

    private boolean validateTablespaceRemaps(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        if (!hasElements(request.tablespaceRemaps())) {
            return true;
        }

        Set<String> sources = new HashSet<>();

        boolean valid = true;

        for (TablespaceRemap remap :
                request.tablespaceRemaps()) {

            if (remap == null
                    || remap.source() == null
                    || remap.target() == null) {
                continue;
            }

            if (Objects.equals(
                    remap.source(), remap.target())) {

                valid &= reject(
                        context,
                        "tablespaceRemaps",
                        "Source and target tablespaces must differ: "
                                + remap.source()
                );
            }

            if (!sources.add(remap.source())) {

                valid &= reject(
                        context,
                        "tablespaceRemaps",
                        "Multiple remaps for tablespace: "
                                + remap.source()
                );
            }
        }

        return valid;
    }

    private boolean validateTableRemaps(
            DataPumpImportRequest request,
            ConstraintValidatorContext context) {

        if (!hasElements(request.tableRemaps())) {
            return true;
        }

        Set<String> sources = new HashSet<>();
        Set<String> targets = new HashSet<>();

        boolean valid = true;

        for (TableRemap remap : request.tableRemaps()) {

            if (remap == null
                    || remap.schema() == null
                    || remap.source() == null
                    || remap.target() == null) {
                continue;
            }

            String source =
                    remap.schema() + "." + remap.source();

            String target =
                    remap.schema() + "." + remap.target();

            if (source.equals(target)) {

                valid &= reject(
                        context,
                        "tableRemaps",
                        "Source and target tables must differ: "
                                + source
                );
            }

            if (!sources.add(source)) {

                valid &= reject(
                        context,
                        "tableRemaps",
                        "Multiple remaps for table: " + source
                );
            }

            if (!targets.add(target)) {

                valid &= reject(
                        context,
                        "tableRemaps",
                        "Multiple tables mapped to: " + target
                );
            }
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

    private boolean reject(
            ConstraintValidatorContext context,
            String field,
            String message) {

        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(field)
                .addConstraintViolation();

        return false;
    }
}
