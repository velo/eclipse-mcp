package com.eclipse.mcp.server.tools;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Path;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IField;
import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.IMethod;
import org.eclipse.jdt.core.IType;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.refactoring.IJavaRefactorings;
import org.eclipse.jdt.core.refactoring.descriptors.RenameJavaElementDescriptor;
import org.eclipse.ltk.core.refactoring.Change;
import org.eclipse.ltk.core.refactoring.Refactoring;
import org.eclipse.ltk.core.refactoring.RefactoringCore;
import org.eclipse.ltk.core.refactoring.RefactoringStatus;
import org.eclipse.ui.PlatformUI;

public class RefactorActionsTool implements Tool {

    @Override
    @SuppressWarnings("unchecked")
    public Object execute(Map<String, Object> arguments) throws Exception {
        String filePath = (String) arguments.get("filePath");
        String action = (String) arguments.get("action");
        Map<String, Object> parameters = (Map<String, Object>) arguments.get("parameters");

        if (filePath == null || filePath.trim().isEmpty()) {
            throw new IllegalArgumentException("filePath is required");
        }

        if (action == null || action.trim().isEmpty()) {
            throw new IllegalArgumentException("action is required");
        }

        return PlatformUI.getWorkbench().getDisplay().syncCall(() -> {
            try {
                return executeRefactorAction(filePath, action, parameters);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private Map<String, Object> executeRefactorAction(String filePath, String action, Map<String, Object> parameters) throws Exception {
        IFile file = ResourcesPlugin.getWorkspace().getRoot().getFile(new Path(filePath));
        if (!file.exists()) {
            throw new IllegalArgumentException("File not found: " + filePath);
        }

        ICompilationUnit cu = JavaCore.createCompilationUnitFrom(file);
        if (cu == null) {
            throw new IllegalArgumentException("Not a Java file: " + filePath);
        }

        if (parameters == null) {
            parameters = new HashMap<>();
        }

        switch (action) {
            case "rename":
                return performRename(cu, parameters);
            case "extract_method":
                return performExtractMethod(cu, parameters);
            case "extract_variable":
                return performExtractVariable(cu, parameters);
            case "inline":
                return performInline(cu, parameters);
            case "move":
                return performMove(cu, parameters);
            default:
                throw new IllegalArgumentException("Unknown action: " + action
                    + ". Supported: rename, extract_method, extract_variable, inline, move");
        }
    }

    private Map<String, Object> performRename(ICompilationUnit cu, Map<String, Object> parameters) throws Exception {
        String elementName = (String) parameters.get("elementName");
        String newName = (String) parameters.get("newName");

        if (newName == null || newName.trim().isEmpty()) {
            throw new IllegalArgumentException("parameters.newName is required for rename");
        }

        IJavaElement element = resolveElement(cu, elementName);

        String descriptorId = getRenameDescriptorId(element);

        RenameJavaElementDescriptor descriptor = (RenameJavaElementDescriptor)
            RefactoringCore.getRefactoringContribution(descriptorId).createDescriptor();
        descriptor.setJavaElement(element);
        descriptor.setNewName(newName);
        descriptor.setUpdateReferences(true);

        if (element.getElementType() == IJavaElement.TYPE) {
            descriptor.setUpdateQualifiedNames(true);
            descriptor.setUpdateSimilarDeclarations(false);
        }

        return executeRefactoring(descriptor, "rename");
    }

    private Map<String, Object> performExtractMethod(ICompilationUnit cu, Map<String, Object> parameters) throws Exception {
        Integer offset = getIntParam(parameters, "offset");
        Integer length = getIntParam(parameters, "length");
        String methodName = (String) parameters.get("methodName");

        if (offset == null || length == null) {
            throw new IllegalArgumentException("parameters.offset and parameters.length are required for extract_method");
        }
        if (methodName == null || methodName.trim().isEmpty()) {
            throw new IllegalArgumentException("parameters.methodName is required for extract_method");
        }

        Class<?> clazz = Class.forName("org.eclipse.jdt.internal.corext.refactoring.code.ExtractMethodRefactoring");
        Constructor<?> ctor = clazz.getConstructor(ICompilationUnit.class, int.class, int.class);
        Refactoring refactoring = (Refactoring) ctor.newInstance(cu, offset.intValue(), length.intValue());

        Method setMethodName = clazz.getMethod("setMethodName", String.class);
        setMethodName.invoke(refactoring, methodName);

        Method setVisibility = clazz.getMethod("setVisibility", int.class);
        setVisibility.invoke(refactoring, org.eclipse.jdt.core.dom.Modifier.PRIVATE);

        return executeRefactoringDirect(refactoring, "extract_method");
    }

    private Map<String, Object> performExtractVariable(ICompilationUnit cu, Map<String, Object> parameters) throws Exception {
        Integer offset = getIntParam(parameters, "offset");
        Integer length = getIntParam(parameters, "length");
        String variableName = (String) parameters.get("variableName");

        if (offset == null || length == null) {
            throw new IllegalArgumentException("parameters.offset and parameters.length are required for extract_variable");
        }
        if (variableName == null || variableName.trim().isEmpty()) {
            throw new IllegalArgumentException("parameters.variableName is required for extract_variable");
        }

        Class<?> clazz = Class.forName("org.eclipse.jdt.internal.corext.refactoring.code.ExtractTempRefactoring");
        Constructor<?> ctor = clazz.getConstructor(ICompilationUnit.class, int.class, int.class);
        Refactoring refactoring = (Refactoring) ctor.newInstance(cu, offset.intValue(), length.intValue());

        Method setTempName = clazz.getMethod("setTempName", String.class);
        setTempName.invoke(refactoring, variableName);

        return executeRefactoringDirect(refactoring, "extract_variable");
    }

    private Map<String, Object> performInline(ICompilationUnit cu, Map<String, Object> parameters) throws Exception {
        String elementName = (String) parameters.get("elementName");
        if (elementName == null || elementName.trim().isEmpty()) {
            throw new IllegalArgumentException("parameters.elementName is required for inline");
        }

        IJavaElement element = resolveElement(cu, elementName);

        if (element instanceof IMethod) {
            IMethod method = (IMethod) element;
            int offset = method.getSourceRange().getOffset();
            int length = method.getSourceRange().getLength();

            org.eclipse.jdt.core.dom.CompilationUnit astRoot = createAST(cu);

            Class<?> clazz = Class.forName("org.eclipse.jdt.internal.corext.refactoring.code.InlineMethodRefactoring");
            Method createMethod = clazz.getMethod("create", org.eclipse.jdt.core.ITypeRoot.class,
                org.eclipse.jdt.core.dom.CompilationUnit.class, int.class, int.class);
            Refactoring refactoring = (Refactoring) createMethod.invoke(null, cu, astRoot, offset, length);

            if (refactoring == null) {
                throw new IllegalArgumentException("Cannot create inline refactoring for method: " + elementName);
            }

            return executeRefactoringDirect(refactoring, "inline");
        }

        throw new IllegalArgumentException("Inline is only supported for methods. Element '" + elementName + "' is not a method.");
    }

    private Map<String, Object> performMove(ICompilationUnit cu, Map<String, Object> parameters) throws Exception {
        throw new UnsupportedOperationException("Move refactoring is not yet implemented headlessly. Use Eclipse IDE directly.");
    }

    private IJavaElement resolveElement(ICompilationUnit cu, String elementName) throws Exception {
        IType primaryType = cu.getTypes()[0];

        if (elementName == null || elementName.trim().isEmpty() || elementName.equals(primaryType.getElementName())) {
            return primaryType;
        }

        for (IField field : primaryType.getFields()) {
            if (field.getElementName().equals(elementName)) {
                return field;
            }
        }

        for (IMethod method : primaryType.getMethods()) {
            if (method.getElementName().equals(elementName)) {
                return method;
            }
        }

        for (IType innerType : primaryType.getTypes()) {
            if (innerType.getElementName().equals(elementName)) {
                return innerType;
            }
        }

        throw new IllegalArgumentException("Element not found: " + elementName + " in " + primaryType.getElementName());
    }

    private String getRenameDescriptorId(IJavaElement element) {
        switch (element.getElementType()) {
            case IJavaElement.TYPE:
                return IJavaRefactorings.RENAME_TYPE;
            case IJavaElement.METHOD:
                return IJavaRefactorings.RENAME_METHOD;
            case IJavaElement.FIELD:
                return IJavaRefactorings.RENAME_FIELD;
            case IJavaElement.LOCAL_VARIABLE:
                return IJavaRefactorings.RENAME_LOCAL_VARIABLE;
            case IJavaElement.COMPILATION_UNIT:
                return IJavaRefactorings.RENAME_COMPILATION_UNIT;
            default:
                throw new IllegalArgumentException("Cannot rename element of type: " + element.getClass().getSimpleName());
        }
    }

    private Map<String, Object> executeRefactoring(RenameJavaElementDescriptor descriptor, String action) throws Exception {
        RefactoringStatus status = new RefactoringStatus();
        Refactoring refactoring = descriptor.createRefactoring(status);

        if (status.hasFatalError()) {
            return errorResult(action, "Failed to create refactoring: " + status.getMessageMatchingSeverity(RefactoringStatus.FATAL));
        }

        return executeRefactoringDirect(refactoring, action);
    }

    private Map<String, Object> executeRefactoringDirect(Refactoring refactoring, String action) throws Exception {
        NullProgressMonitor monitor = new NullProgressMonitor();

        RefactoringStatus initialStatus = refactoring.checkInitialConditions(monitor);
        if (initialStatus.hasFatalError()) {
            return errorResult(action, "Initial conditions failed: " + initialStatus.getMessageMatchingSeverity(RefactoringStatus.FATAL));
        }

        RefactoringStatus finalStatus = refactoring.checkFinalConditions(monitor);
        if (finalStatus.hasFatalError()) {
            return errorResult(action, "Final conditions failed: " + finalStatus.getMessageMatchingSeverity(RefactoringStatus.FATAL));
        }

        Change change = refactoring.createChange(monitor);
        change.perform(monitor);

        List<String> warnings = new ArrayList<>();
        if (initialStatus.hasWarning()) {
            warnings.add(initialStatus.getMessageMatchingSeverity(RefactoringStatus.WARNING));
        }
        if (finalStatus.hasWarning()) {
            warnings.add(finalStatus.getMessageMatchingSeverity(RefactoringStatus.WARNING));
        }

        Map<String, Object> result = new HashMap<>();
        result.put("status", "success");
        result.put("action", action);
        result.put("changeName", change.getName());
        if (!warnings.isEmpty()) {
            result.put("warnings", warnings);
        }
        return result;
    }

    private Map<String, Object> errorResult(String action, String message) {
        Map<String, Object> result = new HashMap<>();
        result.put("status", "failed");
        result.put("action", action);
        result.put("error", message);
        return result;
    }

    private Integer getIntParam(Map<String, Object> params, String key) {
        Object val = params.get(key);
        if (val == null) return null;
        if (val instanceof Integer) return (Integer) val;
        if (val instanceof Number) return ((Number) val).intValue();
        return Integer.parseInt(val.toString());
    }

    private org.eclipse.jdt.core.dom.CompilationUnit createAST(ICompilationUnit cu) {
        org.eclipse.jdt.core.dom.ASTParser parser = org.eclipse.jdt.core.dom.ASTParser.newParser(org.eclipse.jdt.core.dom.AST.getJLSLatest());
        parser.setSource(cu);
        parser.setResolveBindings(true);
        return (org.eclipse.jdt.core.dom.CompilationUnit) parser.createAST(null);
    }
}
