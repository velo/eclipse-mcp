package com.eclipse.mcp.server.tools;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Path;
import org.eclipse.jdt.core.Flags;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IField;
import org.eclipse.jdt.core.IMethod;
import org.eclipse.jdt.core.IType;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.Signature;
import org.eclipse.ui.PlatformUI;

public class SourceActionsTool implements Tool {

    @Override
    @SuppressWarnings("unchecked")
    public Object execute(Map<String, Object> arguments) throws Exception {
        String filePath = (String) arguments.get("filePath");
        String action = (String) arguments.get("action");
        List<String> fields = (List<String>) arguments.get("fields");

        if (filePath == null || filePath.trim().isEmpty()) {
            throw new IllegalArgumentException("filePath is required");
        }

        if (action == null || action.trim().isEmpty()) {
            throw new IllegalArgumentException("action is required");
        }

        return PlatformUI.getWorkbench().getDisplay().syncCall(() -> {
            try {
                return executeSourceAction(filePath, action, fields);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private Map<String, Object> executeSourceAction(String filePath, String action, List<String> fieldFilter) throws Exception {
        IFile file = ResourcesPlugin.getWorkspace().getRoot().getFile(new Path(filePath));
        if (!file.exists()) {
            throw new IllegalArgumentException("File not found: " + filePath);
        }

        ICompilationUnit cu = JavaCore.createCompilationUnitFrom(file);
        if (cu == null) {
            throw new IllegalArgumentException("Not a Java file: " + filePath);
        }

        IType type = cu.getTypes()[0];
        IField[] allFields = type.getFields();
        IField[] selectedFields = filterFields(allFields, fieldFilter);

        if (selectedFields.length == 0) {
            throw new IllegalArgumentException("No fields found in " + type.getElementName());
        }

        NullProgressMonitor monitor = new NullProgressMonitor();
        List<String> generated = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        switch (action) {
            case "generate_getters_setters":
                generateGettersSetters(type, selectedFields, monitor, generated, skipped);
                break;
            case "generate_constructor":
                generateConstructor(type, selectedFields, monitor, generated, skipped);
                break;
            case "generate_toString":
                generateToString(type, selectedFields, monitor, generated, skipped);
                break;
            case "generate_hashcode_equals":
                generateHashCodeEquals(type, selectedFields, monitor, generated, skipped);
                break;
            default:
                throw new IllegalArgumentException("Unknown action: " + action);
        }

        cu.save(monitor, true);

        Map<String, Object> result = new HashMap<>();
        result.put("status", "success");
        result.put("filePath", filePath);
        result.put("action", action);
        result.put("typeName", type.getElementName());
        result.put("generatedMethods", generated);
        result.put("skippedMethods", skipped);
        return result;
    }

    private void generateGettersSetters(IType type, IField[] fields, NullProgressMonitor monitor,
            List<String> generated, List<String> skipped) throws Exception {
        for (IField field : fields) {
            if (Flags.isStatic(field.getFlags())) continue;

            String fieldName = field.getElementName();
            String typeSig = field.getTypeSignature();
            String typeName = Signature.toString(typeSig);
            boolean isBool = "boolean".equals(typeName);

            String getterName = isBool ? "is" + capitalize(fieldName) : "get" + capitalize(fieldName);
            if (!methodExists(type, getterName)) {
                String getter = "\tpublic " + typeName + " " + getterName + "() {\n"
                    + "\t\treturn " + fieldName + ";\n"
                    + "\t}\n";
                type.createMethod(getter, null, false, monitor);
                generated.add(getterName);
            } else {
                skipped.add(getterName);
            }

            String setterName = "set" + capitalize(fieldName);
            if (!methodExists(type, setterName)) {
                String setter = "\tpublic void " + setterName + "(" + typeName + " " + fieldName + ") {\n"
                    + "\t\tthis." + fieldName + " = " + fieldName + ";\n"
                    + "\t}\n";
                type.createMethod(setter, null, false, monitor);
                generated.add(setterName);
            } else {
                skipped.add(setterName);
            }
        }
    }

    private void generateConstructor(IType type, IField[] fields, NullProgressMonitor monitor,
            List<String> generated, List<String> skipped) throws Exception {
        String className = type.getElementName();

        StringBuilder params = new StringBuilder();
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (Flags.isStatic(fields[i].getFlags())) continue;
            String fieldName = fields[i].getElementName();
            String typeName = Signature.toString(fields[i].getTypeSignature());
            if (params.length() > 0) {
                params.append(", ");
            }
            params.append(typeName).append(" ").append(fieldName);
            body.append("\t\tthis.").append(fieldName).append(" = ").append(fieldName).append(";\n");
        }

        String paramTypes = buildParamTypeSignatures(fields);
        if (type.getMethod(className, paramTypes.isEmpty() ? new String[0] : paramTypes.split(",")) != null
                && type.getMethod(className, paramTypes.isEmpty() ? new String[0] : paramTypes.split(",")).exists()) {
            skipped.add(className + "(...)");
            return;
        }

        String constructor = "\tpublic " + className + "(" + params + ") {\n"
            + body
            + "\t}\n";
        type.createMethod(constructor, null, false, monitor);
        generated.add(className + "(" + params + ")");
    }

    private void generateToString(IType type, IField[] fields, NullProgressMonitor monitor,
            List<String> generated, List<String> skipped) throws Exception {
        if (methodExists(type, "toString")) {
            IMethod existing = type.getMethod("toString", new String[0]);
            if (existing.exists()) {
                existing.delete(false, monitor);
            }
        }

        String className = type.getElementName();
        StringBuilder sb = new StringBuilder();
        sb.append("\t@Override\n");
        sb.append("\tpublic String toString() {\n");
        sb.append("\t\treturn \"").append(className).append("[\"");

        boolean first = true;
        for (IField field : fields) {
            if (Flags.isStatic(field.getFlags())) continue;
            String fieldName = field.getElementName();
            if (!first) {
                sb.append("\n\t\t\t+ \", ");
            } else {
                sb.append("\n\t\t\t+ \"");
                first = false;
            }
            sb.append(fieldName).append("=\" + ").append(fieldName);
        }
        sb.append("\n\t\t\t+ \"]\";\n");
        sb.append("\t}\n");

        type.createMethod(sb.toString(), null, false, monitor);
        generated.add("toString");
    }

    private void generateHashCodeEquals(IType type, IField[] fields, NullProgressMonitor monitor,
            List<String> generated, List<String> skipped) throws Exception {
        String className = type.getElementName();

        // hashCode
        if (methodExists(type, "hashCode")) {
            IMethod existing = type.getMethod("hashCode", new String[0]);
            if (existing.exists()) existing.delete(false, monitor);
        }

        StringBuilder hashFields = new StringBuilder();
        for (IField field : fields) {
            if (Flags.isStatic(field.getFlags())) continue;
            if (hashFields.length() > 0) hashFields.append(", ");
            hashFields.append(field.getElementName());
        }

        String hashCode = "\t@Override\n"
            + "\tpublic int hashCode() {\n"
            + "\t\treturn java.util.Objects.hash(" + hashFields + ");\n"
            + "\t}\n";
        type.createMethod(hashCode, null, false, monitor);
        generated.add("hashCode");

        // equals
        if (methodExists(type, "equals")) {
            IMethod existing = type.getMethod("equals", new String[]{"QObject;"});
            if (existing.exists()) existing.delete(false, monitor);
        }

        StringBuilder equalsFields = new StringBuilder();
        for (IField field : fields) {
            if (Flags.isStatic(field.getFlags())) continue;
            String fieldName = field.getElementName();
            if (equalsFields.length() > 0) equalsFields.append("\n\t\t\t&& ");
            equalsFields.append("java.util.Objects.equals(").append(fieldName).append(", other.").append(fieldName).append(")");
        }

        String equals = "\t@Override\n"
            + "\tpublic boolean equals(Object obj) {\n"
            + "\t\tif (this == obj) return true;\n"
            + "\t\tif (obj == null || getClass() != obj.getClass()) return false;\n"
            + "\t\t" + className + " other = (" + className + ") obj;\n"
            + "\t\treturn " + equalsFields + ";\n"
            + "\t}\n";
        type.createMethod(equals, null, false, monitor);
        generated.add("equals");
    }

    private IField[] filterFields(IField[] allFields, List<String> fieldFilter) throws Exception {
        if (fieldFilter == null || fieldFilter.isEmpty()) {
            return allFields;
        }
        List<IField> filtered = new ArrayList<>();
        for (IField field : allFields) {
            if (fieldFilter.contains(field.getElementName())) {
                filtered.add(field);
            }
        }
        return filtered.toArray(new IField[0]);
    }

    private boolean methodExists(IType type, String methodName) throws Exception {
        for (IMethod method : type.getMethods()) {
            if (method.getElementName().equals(methodName)) {
                return true;
            }
        }
        return false;
    }

    private String capitalize(String name) {
        if (name == null || name.isEmpty()) return name;
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private String buildParamTypeSignatures(IField[] fields) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (IField field : fields) {
            if (Flags.isStatic(field.getFlags())) continue;
            if (sb.length() > 0) sb.append(",");
            sb.append(field.getTypeSignature());
        }
        return sb.toString();
    }
}
