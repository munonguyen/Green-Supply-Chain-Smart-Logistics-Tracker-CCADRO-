import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import java.io.IOException;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import javax.tools.*;

/** Parse Java syntax, without loading application classes or executing annotation processors. */
public class ControllerBoundaryCheck {
    private static final Set<String> BUSINESS_CALLS = Set.of(
            "requireOwner", "requireTrip", "isDriver", "hasRole", "hasAuthority",
            "setActor", "setReviewedBy", "stream", "filter", "forEach", "map");

    static class Boundaries extends TreePathScanner<Void, Void> {
        final List<String> violations = new ArrayList<>();
        boolean controller;
        String location = "";
        int controllers;

        void reject(String reason) { if (controller) violations.add(location + ": " + reason); }
        @Override public Void visitClass(ClassTree tree, Void unused) {
            boolean previous = controller;
            String oldLocation = location;
            controller = controller || tree.getModifiers().getAnnotations().stream().anyMatch(annotation ->
                    annotation.getAnnotationType().toString().matches("(?:.*\\.)?RestController"));
            if (controller && !previous) controllers++;
            location = tree.getSimpleName().toString();
            super.visitClass(tree, unused);
            controller = previous;
            location = oldLocation;
            return null;
        }
        @Override public Void visitMethod(MethodTree tree, Void unused) {
            String previous = location;
            location += "." + tree.getName();
            super.visitMethod(tree, unused);
            location = previous;
            return null;
        }
        @Override public Void visitVariable(VariableTree tree, Void unused) {
            if (controller && getCurrentPath().getParentPath().getLeaf() instanceof ClassTree
                    && tree.getType().toString().matches(".*(?:Repository|Mapper|JdbcTemplate|EntityManager|DataSource)(?:<.*>)?")) {
                reject("persistence/DTO mapper dependency belongs in a service: " + tree.getName());
            }
            return super.visitVariable(tree, unused);
        }
        @Override public Void visitIf(IfTree tree, Void unused) { reject("business branching"); return super.visitIf(tree, unused); }
        @Override public Void visitConditionalExpression(ConditionalExpressionTree tree, Void unused) { reject("conditional expression"); return super.visitConditionalExpression(tree, unused); }
        @Override public Void visitSwitch(SwitchTree tree, Void unused) { reject("business switch"); return super.visitSwitch(tree, unused); }
        @Override public Void visitSwitchExpression(SwitchExpressionTree tree, Void unused) { reject("business switch expression"); return super.visitSwitchExpression(tree, unused); }
        @Override public Void visitForLoop(ForLoopTree tree, Void unused) { reject("business loop"); return super.visitForLoop(tree, unused); }
        @Override public Void visitEnhancedForLoop(EnhancedForLoopTree tree, Void unused) { reject("business loop"); return super.visitEnhancedForLoop(tree, unused); }
        @Override public Void visitWhileLoop(WhileLoopTree tree, Void unused) { reject("business loop"); return super.visitWhileLoop(tree, unused); }
        @Override public Void visitDoWhileLoop(DoWhileLoopTree tree, Void unused) { reject("business loop"); return super.visitDoWhileLoop(tree, unused); }
        @Override public Void visitTry(TryTree tree, Void unused) { reject("exception orchestration belongs in service/advice"); return super.visitTry(tree, unused); }
        private boolean responseWrapping(MethodInvocationTree tree) {
            return tree.getMethodSelect() instanceof MemberSelectTree method
                    && method.getIdentifier().contentEquals("map")
                    && tree.getArguments().size() == 1
                    && tree.getArguments().get(0) instanceof MemberReferenceTree reference
                    && reference.getName().contentEquals("success")
                    && reference.getQualifierExpression().toString().equals("ApiResponse");
        }
        @Override public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
            if (tree.getMethodSelect() instanceof MemberSelectTree select && BUSINESS_CALLS.contains(select.getIdentifier().toString()) && !responseWrapping(tree)) {
                reject("business validation/mapping: " + select.getIdentifier());
            }
            return super.visitMethodInvocation(tree, unused);
        }
    }

    static Boundaries inspect(Iterable<? extends JavaFileObject> sources) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("Controller check requires JDK 17, not a JRE");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            JavacTask task = (JavacTask) compiler.getTask(null, manager, diagnostics, List.of("-proc:none"), null, sources);
            Boundaries visitor = new Boundaries();
            for (CompilationUnitTree unit : task.parse()) visitor.scan(unit, null);
            if (diagnostics.getDiagnostics().stream().anyMatch(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)) {
                throw new IllegalArgumentException("Controller source syntax is invalid");
            }
            return visitor;
        }
    }

    static JavaFileObject source(String code) {
        return new SimpleJavaFileObject(URI.create("string:///ExampleController.java"), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignoreErrors) { return code; }
        };
    }

    static void selfTest() throws IOException {
        String valid = "@RestController class ExampleController { SomeService service; Object get(String id) { return ApiResponse.success(service.get(id)); } }";
        if (!inspect(List.of(source(valid))).violations.isEmpty()) throw new AssertionError("Delegating controller must pass");
        String reactive = "@RestController class ExampleController { SomeService service; Object get() { return service.get().map(ApiResponse::success); } }";
        if (!inspect(List.of(source(reactive))).violations.isEmpty()) throw new AssertionError("Reactive response wrapping must pass");
        String literal = "@RestController class ExampleController { String get() { /* if (true) {} */ return \"if (role) mapper.map()\"; } }";
        if (!inspect(List.of(source(literal))).violations.isEmpty()) throw new AssertionError("Comments/strings are not code");
        for (String body : List.of(
                "Object get() { if (role) return a; return b; }",
                "Object get() { return role ? a : b; }",
                "Object get() { request.setActor(user); return service.save(request); }",
                "Object get() { return rows.stream().map(mapper::convert); }",
                "Object get() { return service.get().map(mapper::convert); }",
                "SomeRepository repository; Object get() { return repository.findAll(); }")) {
            String invalid = "@RestController class ExampleController { " + body + " }";
            if (inspect(List.of(source(invalid))).violations.isEmpty()) throw new AssertionError("Boundary regression was accepted");
        }
        System.out.println("PASS controller boundary checker fixtures");
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 1 && args[0].equals("--self-test")) { selfTest(); return; }
        Path root = Path.of(args.length == 0 ? "backend" : args[0]);
        List<Path> files;
        try (var paths = Files.walk(root)) {
            files = paths.filter(path -> path.toString().contains("/src/main/java/")
                    && path.getFileName().toString().endsWith("Controller.java")).sorted().toList();
        }
        if (files.isEmpty()) throw new IllegalArgumentException("No controller sources found");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, Locale.ROOT, null)) {
            Boundaries result = inspect(manager.getJavaFileObjectsFromPaths(files));
            if (result.controllers == 0) throw new IllegalArgumentException("No REST controllers found");
            if (!result.violations.isEmpty()) {
                result.violations.forEach(System.err::println);
                System.exit(1);
            }
            System.out.println("PASS thin-controller boundaries: " + result.controllers + " REST controllers");
        }
    }
}
