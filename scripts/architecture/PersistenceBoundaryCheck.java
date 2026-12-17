import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

/** Syntax-level architecture checks: no application dependencies or annotation processors are loaded. */
public class PersistenceBoundaryCheck {
    static final class Boundaries extends TreePathScanner<Void, Void> {
        final List<String> violations = new ArrayList<>();

        String pkg;
        boolean persistence;
        boolean configuration;
        boolean utility;
        boolean validation;
        boolean reactive;

        void reject(String message) { violations.add(pkg + ": " + message); }
        boolean forbiddenType(String value) {
            return value.matches(".*\\b(?:JdbcTemplate|NamedParameterJdbcTemplate|EntityManager|CriteriaBuilder|CriteriaQuery)\\b.*");
        }
        @Override public Void visitCompilationUnit(CompilationUnitTree unit, Void unused) {
            pkg = unit.getPackageName().toString();
            persistence = pkg.contains(".repository");
            utility = pkg.contains(".utils");
            validation = pkg.contains(".validation");
            reactive = pkg.startsWith("com.ccadro.gateway") || unit.getImports().stream()
                    .anyMatch(i -> i.getQualifiedIdentifier().toString().matches("reactor\\.core\\.publisher\\.(?:Mono|Flux|\\*)"));
            configuration = unit.getTypeDecls().stream().filter(ClassTree.class::isInstance).map(ClassTree.class::cast)
                    .flatMap(tree -> tree.getModifiers().getAnnotations().stream())
                    .anyMatch(a -> a.getAnnotationType().toString().matches("(?:.*\\.)?Configuration"));
            if (pkg.matches(".*\\.(?:util|validate|validator)(?:\\..*)?")) reject("use utils/validation packages");
            return super.visitCompilationUnit(unit, unused);
        }
        @Override public Void visitImport(ImportTree tree, Void unused) {
            String value = tree.getQualifiedIdentifier().toString();
            if (!persistence && !configuration && (forbiddenType(value)
                    || value.matches("com\\.ccadro\\.pagination\\.(?:JpaPages|JdbcPages|NativePages)(?:\\..*)?"))) reject("persistence API import outside repository: " + value);
            if (persistence && value.matches("com\\.ccadro\\.[^.]+\\.(?:service|controller|security)\\..*"))
                reject("repository depends on an application/HTTP/security type: " + value);
            if ((utility || validation) && value.matches("com\\.ccadro\\.[^.]+\\.(?:service|controller)\\..*"))
                reject("utility/validation depends on application layer: " + value);
            return null;
        }
        @Override public Void visitVariable(VariableTree tree, Void unused) {
            String type = tree.getType() == null ? "" : tree.getType().toString();
            if (!persistence && !configuration && forbiddenType(type)) reject("persistence variable outside repository: " + tree.getName());
            if (utility && type.matches(".*(?:Repository|Service)(?:<.*>)?")) reject("utility depends on a repository/service");
            return super.visitVariable(tree, unused);
        }
        @Override public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
            if (persistence && tree.toString().matches("com\\.ccadro\\.[^.]+\\.(?:service|controller|security)\\..*"))
                reject("repository uses fully qualified application type");
            return super.visitMemberSelect(tree, unused);
        }
        @Override public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
            if (!persistence && !configuration && tree.getMethodSelect().toString()
                    .matches("(?:.*\\.)?(?:JpaPages|JdbcPages|NativePages)\\.(?:query|count)"))
                reject("query construction outside repository");
            String selector = tree.getMethodSelect().toString();
            if ((reactive || selector.startsWith("reactor.core.publisher.")) && selector.matches(".*\\.(?:block|blockFirst|blockLast|subscribe)"))
                reject("reactive request paths must return their publisher without blocking or manual subscription");
            if (selector.matches("(?:reactor\\.core\\.publisher\\.)?Mono\\.just")) {
                new com.sun.source.util.TreeScanner<Void, Void>() {
                    @Override public Void visitMethodInvocation(MethodInvocationTree call, Void ignored) {
                        if (call.getMethodSelect().toString().matches("(?i).*(?:repository|queries|jdbc|entitymanager|em)\\.\\w+"))
                            reject("eager persistence call inside Mono.just");
                        return super.visitMethodInvocation(call, ignored);
                    }
                }.scan(tree.getArguments(), null);
            }
            return super.visitMethodInvocation(tree, unused);
        }
        @Override public Void visitLiteral(LiteralTree tree, Void unused) {
            if (!persistence && !configuration && tree.getValue() instanceof String text
                    && text.strip().matches("(?is)(?:SELECT\\b.+\\bFROM\\b|INSERT\\s+(?:IGNORE\\s+)?INTO\\b|UPDATE\\s+[a-z_`]+\\s+SET\\b|DELETE\\s+FROM\\b).*"))
                reject("SQL literal outside repository");
            return null;
        }
        @Override public Void visitAnnotation(AnnotationTree tree, Void unused) {
            if (utility && tree.getAnnotationType().toString().matches("(?:.*\\.)?(?:Component|Service|Repository|Autowired|Value)"))
                reject("utils must be pure, without injected application state");
            return super.visitAnnotation(tree, unused);
        }
    }
    static Boundaries inspect(Iterable<? extends JavaFileObject> files) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var task = (JavacTask) compiler.getTask(null, null, diagnostics, List.of("-proc:none"), null, files);
        var boundaries = new Boundaries();
        for (var unit : task.parse()) boundaries.scan(unit, null);
        for (var diagnostic : diagnostics.getDiagnostics())
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR) boundaries.violations.add(diagnostic.toString());
        return boundaries;
    }
    static Boundaries snippet(String source) throws Exception {
        return inspect(List.of(new SimpleJavaFileObject(URI.create("string:///Sample.java"), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignore) { return source; }
        }));
    }
    static void selfTest() throws Exception {
        var valid = snippet("package example.repository.custom; class Sample { JdbcTemplate jdbc; String sql = \"SELECT id FROM trip\"; }");
        if (!valid.violations.isEmpty()) throw new AssertionError(valid.violations);
        var service = snippet("package example.service; class Sample { jakarta.persistence.EntityManager em; Object list(){ return JpaPages.query(em); } }");
        if (service.violations.size() != 2) throw new AssertionError(service.violations);
        var sql = snippet("package example.service; class Sample { String sql = \"SELECT id FROM trip\"; }");
        if (sql.violations.isEmpty()) throw new AssertionError("missed SQL literal");
        var utility = snippet("package example.utils; @Component class Sample { TripRepository repo; }");
        if (utility.violations.size() != 2) throw new AssertionError(utility.violations);
        var reverse = snippet("package example.repository.custom; import com.ccadro.asset.service.AssetService; class Sample {} ");
        if (reverse.violations.isEmpty()) throw new AssertionError("missed reverse dependency");
        var blocking = snippet("package example.service; import reactor.core.publisher.Mono; class Sample { Object load(){ return client.get().block(); } }");
        if (blocking.violations.isEmpty()) throw new AssertionError("missed a blocking reactive call");
        var qualifiedBlocking = snippet("package example.service; class Sample { Object load(){ return reactor.core.publisher.Mono.just(1).block(); } }");
        if (qualifiedBlocking.violations.isEmpty()) throw new AssertionError("missed fully qualified blocking call");
        var eager = snippet("package example.service; class Sample { Object load(){ return reactor.core.publisher.Mono.just(repository.findAll()); } }");
        if (eager.violations.isEmpty()) throw new AssertionError("missed eager persistence inside Mono.just");
        var typed = snippet("package example.service; import static com.ccadro.pagination.JpaPages.filters; class Sample {} ");
        if (typed.violations.isEmpty()) throw new AssertionError("missed a persistence filter builder in service");
        var comments = snippet("package example.service; class Sample { /* SELECT id FROM trip */ String message = \"SQL belongs in a repository\"; }");
        if (!comments.violations.isEmpty()) throw new AssertionError(comments.violations);
    }
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) { selfTest(); return; }
        var paths = new ArrayList<Path>();
        try (var files = Files.walk(Path.of(args[0]))) {
            files.filter(path -> path.toString().contains("-service/src/main/java/")
                            || path.toString().contains("api-gateway/src/main/java/")
                            || (path.toString().contains("/src/main/java/")
                                && (path.toString().contains("/utils/") || path.toString().contains("/validation/"))))
                    .filter(path -> path.toString().endsWith(".java")).forEach(paths::add);
        }
        if (paths.isEmpty()) throw new AssertionError("No business service sources found");
        try (var manager = ToolProvider.getSystemJavaCompiler().getStandardFileManager(null, null, null)) {
            var result = inspect(manager.getJavaFileObjectsFromPaths(paths));
            if (!result.violations.isEmpty()) { result.violations.forEach(System.err::println); System.exit(1); }
            System.out.println("Persistence boundaries checked: " + paths.size() + " Java sources");
        }
    }
}
