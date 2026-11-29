# 9. Call Graph

[Contents](00-README.md)

This chapter specifies the rules for building the call edges between methods (call sites) from the results of structure analysis ([Structure and Method Signatures](08-signatures.md)). The graph is the input of reachability analysis ([Reachability](10-reach.md)). The signature form (`declaringType#name(type,...)`), synthetic methods (the default and canonical constructors that are not written, and `X#<clinit>()`), type records and the distinguishing of overlaps are those specified in chapter 8.

Example signatures write the types of package `p` as in `p.Use#go()`. "Edges created" are those recorded as call sites; "edges not created" are those not recorded (including those counted neither as unresolved nor as external calls).

## 9.1 Role and overall flow

- The call graph is built only once per run, for all methods, and is reused by the reachability analysis of every feature. fsa does not build a graph per feature (the time would grow in proportion to the number of features, making the performance targets ([Non-Functional Requirements](16-non-functional.md)) hard to meet).
- A call from a caller to a callee is recorded per call expression in the source (call site), with file, line and column. What can be counted is the number of call sites, not the number of calls (at run time).
- Calls across modules are also resolved and followed. Type resolution refers to the sources of all analysed modules.
- Calls whose callee cannot be identified are not discarded; they are recorded as "unresolved" with the call site and the reason (9.10). Edges are never created by guessing.
- Graph building (syntax tree walking, type resolution, override tests) runs on the dedicated parser thread (64 MB stack; [Non-Functional Requirements](16-non-functional.md)), not in parallel.

The processing order is as follows.

1. Check the dependency JARs and choose the usable ones (the checking rules are in [Input Formats](06-inputs.md) and [Non-Functional Requirements](16-non-functional.md)).
2. Decide the type hierarchy (9.5) and the synthetic methods (chapter 8).
3. Collect the call expressions and decide their callers (9.2).
4. Assemble the type-resolution component (9.3), resolve each expression exactly once, and record call sites, unresolved calls and the number of external calls (9.4 to 9.10). Close the component.
5. Add the call sites from the plug-in point (9.12).
6. Sort in a fixed order (9.11).

The call graph (`CallGraph`) has the following.

| Item | Content |
|---|---|
| `callSites` | The list of call sites (`CallSite`) |
| `unresolved` | The list of unresolved calls (`UnresolvedCall`). Not used for reachability |
| `syntheticMethods` | Synthetic methods (in lexicographic order of signature) |
| `externalCallCount` | The number of external call (9.9) expressions |
| `diagnostics` | Diagnostics (`CALL_UNRESOLVED` per unresolved call, `CLASSPATH_ENTRY_SKIPPED` for dependency JARs, `CONTRIBUTION_IGNORED` for the plug-in point) |

Items of a call site (`CallSite`):

| Item | Content |
|---|---|
| `callSiteId` | `<relativePath>:<line>:<column>` (the position of 9.2) |
| `caller` | The signature of the caller (a source method or a synthetic method) |
| `callee` | The signature of the callee (a source method or a synthetic method) |
| `relativePath` | The path relative to the project root (with `/` separators) |
| `line`, `column` | Counted from 1 |
| `dispatchTargetCount` | The number of callees of the expression (1 or more; 9.5) |

Items of an unresolved call (`UnresolvedCall`): `callSiteId`, `caller`, `expressionText` (9.10), `reason` (9.10), `relativePath`, `line`.

When one expression has several callees or several callers, one call site is created per pair, all with the same `callSiteId`. Call sites are unique by (`callSiteId`, `caller`, `callee`), and unresolved calls by (`callSiteId`, `caller`). `callSiteId` alone is not unique. The file form of the intermediate data is specified in [Outputs](12-outputs.md).

## 9.2 Collecting call expressions and callers

For each recorded type (chapter 8; enum constant bodies are handled inside the enum) of a parsed file, the syntax tree is walked and call expressions are collected. The walk does not use recursion; it uses JavaParser's `Node.walk(TreeTraversal.PREORDER, ...)` (an explicit stack inside). This keeps deep expressions, such as a concatenation of 30,000 strings, from causing a `StackOverflowError`.

### 9.2.1 Expressions collected and their positions

| Kind of expression | Position (line, column) |
|---|---|
| Method call `a.m()` | Start of the method name |
| `new X(...)` | Start of the expression |
| `this(...)`, `super(...)` | Start of the statement |
| Method reference `X::m`, `X::new` | Start of the expression |
| Enum constant creation `A(1)` | Start of the constant |
| Implicit `super()` (not written) | Start of the constructor declaration. For a synthetic default constructor, start of the type declaration |
| `close()` called implicitly by a try-with-resources resource (one per resource) | Start of the resource node (including `final` and annotations). For `try (r)` and `try (this.f)`, start of the expression |

The position of a method call is the start of its name so that `b()` and `c()` in `a.b().c()` do not get the same position (the start of the expression).

```java
package p;
public class X {
    void a() {
        y();
        this.y();     // line 5. callSiteId is p/X.java:5:14 (position of the name y)
    }
    void y() {}
}
```

- Edges created: `p.X#a()` → `p.X#y()` (`p/X.java:4:9`), `p.X#a()` → `p.X#y()` (`p/X.java:5:14`). Same callee, but two call sites.

### 9.2.2 Callers

| Where the expression is | Caller |
|---|---|
| Body of a method, constructor or compact constructor | That method |
| Default value of an annotation type element | That element |
| Inside a lambda, anonymous class or local class (including a local record), at any nesting depth | The outermost enclosing method |
| Instance field initialiser, instance initializer block | Every constructor that does not start with `this(...)` and every compact constructor. If neither is written, the synthetic default constructor. One expression may have several callers |
| Static field initialiser, static initializer block, interface field initialiser | The type's `X#<clinit>()` |
| Enum constant creation and its arguments, field initialisers in enum constant bodies | The enum's `E#<clinit>()` |
| Body of a method in an enum constant body | That method (`E$C#m()`) |

- A lambda itself is not a call site. The calls inside the lambda body are call sites of the enclosing method.
- Expressions in places where no caller can be decided (e.g. the initialiser of a constant in an annotation type) are not collected.
- Each expression is resolved exactly once, and a call site (or unresolved call) is recorded for each caller.

```java
package p;
public class Batch {
    private static final Registry REGISTRY = Registry.create();
    private final Helper helper = new Helper();
    { helper.prepare(); }
    static { Registry.boot(); }
    public Batch(Service service) { ... }
    public Batch() { this(new Service()); }
    public void run(List<String> ids) {
        ids.forEach(id -> service.handle(id));
        Runnable task = new Runnable() {
            public void run() { service.finish(); }
        };
    }
}
```

- Edges created: `p.Batch#<clinit>()` → `p.Registry#create()`, `p.Batch#<clinit>()` → `p.Registry#boot()`.
- Edges created: `p.Batch#<init>(p.Service)` → `p.Helper#<init>()`, `p.Batch#<init>(p.Service)` → `p.Helper#prepare()`.
- Edges not created: `p.Batch#<init>()` → `p.Helper#prepare()` (for a constructor starting with `this(...)`, the delegated constructor runs the initialisation).
- Edges created: `p.Batch#run(java.util.List)` → `p.Service#handle(java.lang.String)` (inside the lambda), `p.Batch#run(java.util.List)` → `p.Service#finish()` (inside the anonymous class).

## 9.3 Type resolution

The types of receivers and arguments and the declarations of callees are resolved with JavaParser's symbol solver (javaparser-symbol-solver-core; the version is in [Technology Choices](18-tech-stack.md)). Type resolution is based on the sources; types of external libraries are identified with dependency JARs (`--classpath`; [Command Line](05-cli.md), [Input Formats](06-inputs.md)) only when they are given. Without them, calls to types of external libraries are unresolved (`NOT_IN_SOURCE`).

### 9.3.1 Assembling the component

The type-resolution component (`TypeResolution`) is created only once per run. The following are put into a `CombinedTypeSolver` (`IGNORE_NONE`, which does not swallow exceptions), in this order.

1. **Source types** (`SourceTypeSolver`): fsa's own component that looks up types in the syntax trees built by structure analysis. `JavaParserTypeSolver`, which reads the sources of a directory again, is not used (so that syntax trees are not rebuilt). Names are received in JavaParser form (nested types also separated by `.`). The lookup uses the name with the distinguishing mark (`@<path>:<line>`) removed and `$` replaced by `.`. The `module-info` of the analysed project is not used (module boundaries do not affect call resolution).
2. **JDK types**: `ReflectionTypeSolver` given fsa's own predicate (`JdkModulePredicate`). From the boot module layer (`ModuleLayer.boot()`), the packages of the modules whose names start with `java.` or `jdk.` are collected with `Module#getPackages()`, without loading classes, and only types in those packages pass. Package candidates are made by removing one segment at a time from the end of the type name (`java.util.Map.Entry` → `java.util.Map` → `java.util`), in order to resolve nested JDK types. Module names themselves (`java.base` and so on) also pass.
3. **Dependency JAR types**: for each usable JAR, in the order of `--classpath`, a `JarTypeSolver` is created, wrapped in `SafeJarTypeSolver`, and added. `JarTypeSolver` only reads the bytes of class files with javassist and does not load them into a class loader. The manifest `Class-Path` is not followed.

Examples of the JDK type predicate:

| Name | Passes |
|---|---|
| `java.lang.String`, `java.util.Map.Entry`, `java.lang.Thread.State` | Yes |
| `javax.annotation.processing.Processor` (module `java.compiler`), `jdk.jfr.Event`, `java.base` | Yes |
| `javax.inject.Inject`, `com.google.common.collect.ImmutableList`, `org.springframework.context.ApplicationContext` | No |

Types on the tool's own classpath (the unnamed module), such as Spring, Jackson, Guava, JavaParser and fsa itself, do not pass as JDK types. Even if the analysed sources refer to such names, the calls are not external calls; without dependency JARs they are `NOT_IN_SOURCE`.

- **Several source types with the same FQCN**: the one in the caller's module is chosen. If that module has none, or has several, the lookup returns "not found" and the expression becomes `AMBIGUOUS`. The module here is the file path minus the package directories minus a trailing `src/<sourceSet>/java` (`.` if the root is the project root).

  | File path | Package | Module |
  |---|---|---|
  | `web/api/src/main/java/com/example/A.java` | `com.example` | `web/api` |
  | `src/main/java/com/example/A.java` | `com.example` | `.` |
  | `core/src/test/java/com/example/ATest.java` | `com.example` | `core` |
  | `lib/com/example/A.java` | `com.example` | `lib` |
  | `other/A.java` (package and directory do not match) | `com.example` | `other` |
  | `A.java` | none | `.` |

- **Failures inside dependency JARs**: `SafeJarTypeSolver` turns a runtime exception of the inner component into "not found" and goes on searching the following JARs. It reports the JAR and the class name once as a `CLASSPATH_ENTRY_SKIPPED` warning (with the exception class name). A JAR that cannot be opened gets the same warning and is not used.
- **No growing number of open files**: javassist's `ClassPool.cacheOpenedJarFile` is set to `false` once, when the component is first created. Each class file read opens and closes the JAR, which keeps the number of open files low regardless of the number of JARs (so as not to hit the macOS default limit of 256).
- **No preloading**: only the dependency-JAR classes needed for resolution are read. The classes of a JAR are not all read in advance.
- The component reads only the sources, the given dependency JARs and JDK types. It never loads and runs analysed code, and it does not connect to the network ([Non-Functional Requirements](16-non-functional.md)).

### 9.3.2 Attaching the SymbolResolver only during resolution

- Call expressions are resolved directly with `JavaParserFacade.get(combinedTypeSolver)`.
- In addition, from the assembly of the component until `close()`, a `JavaSymbolSolver` using the same root (`CombinedTypeSolver`) is attached as the SymbolResolver to every syntax tree (`CompilationUnit`) of structure analysis (as the `Node.SYMBOL_RESOLVER_KEY` data). Some parts of JavaParser's symbol solver (implicit record accessors and canonical constructors, record components, type inference of calls with lambda or method reference arguments, resolution of nested types and so on) resolve through the syntax tree's SymbolResolver instead of the given TypeSolver; without it, these calls cannot be resolved and fail with `IllegalStateException` (Symbol resolution not configured). The attached component is the same as the root of the resolution component, so what is read does not change.
- It is attached with `Node#setData`, not `JavaSymbolSolver.inject`, and the syntax trees it was attached to are remembered.
- In `close()`, the attached SymbolResolvers are always removed in `finally`, and then `JavaParserFacade.clearInstances()` releases the static per-component tables. Even when analyses run one after another in the same JVM, nothing of the previous analysis remains and results are not mixed. No SymbolResolver remains for components that use the syntax trees later.
- If attaching fails partway, the type tables are released (`clearInstances()`) and the exception is rethrown. If a syntax tree already has another SymbolResolver attached, that is a missed clean-up of a previous analysis, so the ones attached so far are removed and fsa stops with `IllegalStateException` (an internal error; exit code 3; [Command Line](05-cli.md)).
- Only `TypeResolution` may attach a SymbolResolver to syntax trees, and the ArchUnit rule `onlyTypeResolutionAttachesASymbolResolver` enforces this (other components do not depend on `JavaSymbolSolver` or `SymbolResolver` and do not call `inject`, `ParserConfiguration#setSymbolResolver`, `Node#setData` or `Node#removeData`; even inside `TypeResolution`, `inject` is not called).

### 9.3.3 Handling resolution failures

- Exceptions of the component (`UnsolvedSymbolException` for unresolvable symbols, `UnsupportedOperationException` and `IllegalStateException` for unsupported forms, other runtime exceptions) are caught per expression, and processing moves on to the fallback resolver (9.4).
- If a `StackOverflowError` occurs inside the component, the expression becomes unresolved with `RESOLVER_ERROR` and processing continues.
- If the component fails (`RuntimeException`, `StackOverflowError`) in the processing after the callee is decided (computing the declaring type and the name), it is not an internal error; the expression becomes unresolved with `RESOLVER_ERROR` and processing continues.
- Other `Error`s such as `OutOfMemoryError` are not caught (an internal error; exit code 3).

## 9.4 Fallback resolver

Used only for method calls, `new`, `this(...)` and `super(...)` whose callee the type-resolution component could not decide (`FallbackResolver`). It never guesses from the name and argument count alone. Even with a single candidate, it does not take it if an argument type is unknown (the real callee may be a method of the same name inherited from a supertype outside the source).

1. **Receiver type** (method calls):
   - With no receiver or `this.`, the named type that contains the expression.
   - For a name, the first found in this order: an inner local variable, parameter, lambda parameter or pattern variable declared before the use (for `var`, the type is decided only when initialised with `new` or a cast; lambda parameters without a written type are not decided) → a field or record component of the type containing the expression → a type name (type name resolution of [Structure and Method Signatures](08-signatures.md)). If none applies, the name is taken as a type outside the source, `NOT_IN_SOURCE`, if it starts with an upper-case letter, and otherwise `NOT_SUPPORTED_YET`.
   - For `this.f`, the type of that field.
   - Other expressions (such as the return value of a method call) are not decided (`NOT_SUPPORTED_YET`).
2. **Type called**: `new X(...)` is `<init>` of `X`. `this(...)` is `<init>` of the type containing the expression. `super(...)` is `<init>` of the `extends` type of the class containing the expression (`NOT_IN_SOURCE` if there is no `extends`).
3. If the type is not a source type (including arrays): `NOT_IN_SOURCE`.
4. **Candidates**: the methods declared by that type with the same name and the same number of arguments. With no candidate: for a method call on an interface or a class with `extends`, `NOT_SUPPORTED_YET` (the method is inherited from a supertype, which the component should handle); otherwise (implicit constructors, record accessors and so on) `NOT_IN_SOURCE`.
5. **Argument types**: literals (`null`, string, text block, `int`, `long`, `boolean`, `char`, `float`, `double`), the type of `new` and casts, the declared type of variables and fields (varargs as arrays). Otherwise the type-resolution component is asked for the type of the expression (the signature name for a source type, the erased name otherwise). If the component returns "not found" (`UnsolvedSymbolException`), that argument type is in neither the source, the JDK nor the dependency JARs.
   - If some argument type is not found: `NOT_IN_SOURCE`.
   - If some argument type is unknown: `AMBIGUOUS`.
6. **Choice** (when all argument types are known):
   - A single candidate whose argument types match exactly wins.
   - With no exact match, a single candidate to which the arguments can be passed wins. An argument can be passed if, for each argument, one of these holds: the same type; `null` to a reference type; the same type after boxing; to `java.lang.Object` (primitives after boxing); to a source supertype (the type hierarchy and the supertype list of source types); to a JDK or dependency-JAR supertype.
   - Otherwise `AMBIGUOUS`. Widening primitive conversions (`int` → `long` and so on) are not handled.

`NOT_SUPPORTED_YET` is an intermediate value of the fallback resolver and never appears as a final reason (it is re-mapped by 9.10).

```java
public class Canvas {
    public void draw(Shape shape) {}
    public void draw(Thing thing) {}     // Thing is in neither the source nor the JDK
    public void keep(Object value) {}
    public void keep(Thing thing) {}
    public void count(long n) {}
    public void count(Thing thing) {}
}
void run(Canvas canvas, Square square) {  // Square implements Shape
    canvas.draw(square);
    canvas.keep(2);
    canvas.count(3);
}
```

The component cannot resolve the candidate parameter type `Thing` and cannot decide, so the fallback resolver is used.

- Edges created: `run` → `p.Canvas#draw(p.Shape)` (passable to a source supertype), `run` → `p.Canvas#keep(java.lang.Object)` (`int` is passable to `Object` after boxing).
- Edges not created: `canvas.count(3)` is unresolved with `AMBIGUOUS` (widening `int` → `long` is not handled).

```java
public class S extends java.util.ArrayList<String> {
    public boolean add(int x) { return true; }
}
void run(S s, org.lib.Lib lib) {
    s.add(Lib.name());     // Lib is not found unless dependency JARs are given
}
```

- Edges not created: `run` → `p.S#add(int)`. There is exactly one candidate by name and argument count, but it is not taken because the argument type is not found; the call is unresolved with `NOT_IN_SOURCE` (the real callee may be the parent's `add(String)`).

## 9.5 Dispatch expansion, edges to abstract method declarations, and dispatchTargetCount

A call to a method of an interface or a superclass is taken as reaching every implementing (overriding) method in the source, and the fact that there are several implementations is recorded on the call site (`dispatchTargetCount`). Interfaces and classes are handled by the same rules.

Alternatives rejected: taking the implementation if there is one and making the call unresolved if there are several (reach would break in the common "several implementations of an interface" case); stopping at the interface method (implementation methods would never be reached).

### 9.5.1 Type hierarchy

Subtypes are decided by following the supertypes (`extends`, `implements`; for an enum constant body, the enum) of the types of structure analysis (the type records of chapter 8) transitively. Anonymous and local classes are not recorded as types and are not included. The following are treated as final (never overridden): `final` classes, records, and enums without constants that have bodies.

### 9.5.2 Calls not expanded

The following calls are not expanded; the single decided method is the callee (`dispatchTargetCount` is 1).

- Static, private and final methods.
- Methods of types treated as final (9.5.1).
- Constructors, compact constructors and annotation type elements.
- `super.m()`, `super::m`.
- `new`, `this(...)`, `super(...)`, implicit `super()`, enum constant creation (constructor calls are not virtual calls).

### 9.5.3 Expansion (callee is a source method)

1. **Start type**: the receiver's declared type, if it is a source type that has the callee's declaring type as a supertype; otherwise the callee's declaring type. The receiver's declared type is, for a method call, the type of the receiver expression (the type containing the expression when there is no receiver or `this`), and for an implicit `close()`, the resource type (9.7). For a method reference, it is the callee's declaring type.
2. For the start type and each of its subtypes (direct and indirect), decide the method that actually runs when called on an instance of that type.
   - If the type declares a method that overrides (or is) the callee: that method if it has a body; nothing if it is abstract.
   - An interface that is not the start type: nothing (interfaces have no instances).
   - For a class, walk up the superclasses: the first override found (if it has a body; nothing if abstract). Even if the superclass does not inherit the method's type, a method that is the same as seen from the subtype satisfies the interface method.
   - If nothing is found: the default methods of the interfaces implemented by the type and its superclasses whose interfaces are not ancestors of the interface of another found default method (the most specific ones).
3. **Override test**: same name, same number of parameters, and each parameter type equals the parameter type of the supertype's method after substituting the type arguments that the subtype passed to the supertype and erasing them. When type arguments are unknown (raw inheritance, wildcards, the subtype's own type variables passed), a type-variable parameter matches any type. The test always uses this rule (syntax trees and the signatures of structure analysis), never the type-resolution component's own test.
   - Example: `handle(Order)` in a class implementing `Handler<Order>` overrides `Handler<T>#handle(T)`.
4. **Edge to the abstract method declaration**: if the statically decided callee is a source method without a body (an abstract method of an interface, an abstract class or an enum; static and native methods and annotation type elements are excluded), its declaration is added to the methods collected in step 2. The same holds for method calls, method references and implicit `close()`. Edges to implementations with bodies remain as they are.
   - What is added is the statically resolved declaration. If the receiver type only inherits the method from a parent interface, the parent's declaration is added.
   - A call to an interface that redeclares an `Object` method (such as `equals`) adds that interface's declaration.
   - No edge to the declaration is added for default methods, methods with bodies, or declarations of types outside the source (such as `Runnable#run`).
5. The collected methods are de-duplicated and sorted by signature in lexicographic order, and a call site to each is recorded for each caller.
6. **No callee with a body**: if step 2 finds no method with a body, the call is not unresolved in either of the following cases (the code is followed from the method enclosing the place where it is created). Only the call site to the declaration of step 4 remains.
   - The start type or the callee's declaring type is a type that an anonymous class or local class (including a local record) extends or implements, or an ancestor of such a type.
   - The start type or the callee's declaring type is a source interface with exactly one abstract method, and the sources contain at least one lambda or method reference anywhere (the scope is not narrowed further).

   Otherwise the call is unresolved with `NO_IMPLEMENTATION`. If the callee is an abstract method, the call site to the declaration of step 4 also exists, so the same call site appears both as a call site and as an unresolved call.

**dispatchTargetCount**: the number of callees of the expression (including the declaration of step 4; 1 if not expanded), the same value on every call site with the same `callSiteId`. It equals the number of call-site lines for that call site. The same holds for implicit `close()`. Not counting the declaration is rejected (since there is an edge to the declaration, the count matches the number of lines).

Example 1: an interface and two implementations.

```java
public interface PaymentService { void pay(); }
public class Card implements PaymentService { public void pay() {} }
public class Bank implements PaymentService { public void pay() {} }
public class Use {
    private PaymentService payment;
    public void run() { payment.pay(); }     // line 5
}
```

- Edges created: `p.Use#run()` → `p.Bank#pay()`, → `p.Card#pay()`, → `p.PaymentService#pay()` (all three with the same `callSiteId`, `dispatchTargetCount` 3). No unresolved call.

Example 2: an interface with no implementation.

```java
public interface Gateway { void send(); void stop(); }
public class Use {
    private Gateway gateway;
    public void run() { gateway.send(); }
}
```

- Edges created: `p.Use#run()` → `p.Gateway#send()` (`dispatchTargetCount` 1).
- In addition, a `NO_IMPLEMENTATION` unresolved call with the same `callSiteId` is recorded.

Example 3: an interface implemented only by a lambda.

```java
public interface Hook { void fire(); }
public class Use {
    private final Hook hook = () -> {};
    public void run() { hook.fire(); }
}
```

- Edges created: `p.Use#run()` → `p.Hook#fire()` (1). Not unresolved.

Example 4: an abstract method inherited from a parent interface.

```java
public interface Named { String name(); }
public interface Person extends Named { int age(); }
public class Bob implements Person { public String name() {...} public int age() {...} }
void run() { person.name(); }     // person is of type Person
```

- Edges created: `run` → `p.Bob#name()`, → `p.Named#name()` (2). `p.Person` has no declaration of `name()`, so the statically decided parent declaration `p.Named#name()` is added.

Example 5: an abstract class and a method reference, and an abstract enum method.

```java
public abstract class Shape { abstract int area(); }
public class Square extends Shape { int area() { return 1; } }
public enum Op { ADD { int apply() { return 1; } }; abstract int apply(); }
void run() {
    shape.area();                         // line 6
    IntSupplier size = shape::area;       // line 7
    op.apply();
}
```

- Edges created: line 6, `run` → `p.Shape#area()`, → `p.Square#area()` (2). Line 7 has the same two (2).
- Edges created: `run` → `p.Op#apply()`, → `p.Op$ADD#apply()` (2).

Example 6: a default method, a declaration outside the source, and a method with a body.

```java
public interface Greeter { default String greet() { return "hi"; } }
public class Loud implements Greeter {}
public class Job implements Runnable { public void run() {} }
void run() { greeter.greet(); job.run(); plain.go(); }   // job is of type Runnable
```

- Edges created: → `p.Greeter#greet()` (1), → `p.Job#run()` (1; 9.5.4), → `p.Plain#go()` (1). No edge to a declaration is added.

### 9.5.4 Expansion of methods outside the source

When the callee is a method of a JDK or dependency-JAR type, is neither static nor private, and is not called through `super` (method calls, method references, implicit `close()`), it is expanded to overrides in the source.

- If the receiver's declared type is a source type, that type and its subtypes are the instance types. If it is a type outside the source, the source types that extend or implement it (including those reached by following supertypes outside the source with the component) are the instance types. If the receiver type is unknown, the method's declaring type is used as the receiver type.
- If the receiver's declared type is `java.lang.Object`, the call is not expanded. A type variable is taken as its erasure (its bound if it has one, otherwise `java.lang.Object`), so an unbounded type variable is not expanded, and a bounded type variable is expanded with its bound as the receiver.
- For each instance type, the source method that actually runs is collected by the same rule as step 2 of 9.5.3. The override test compares with the parameter types of the method outside the source after substituting the type arguments as seen from the source type and erasing them (a parameter that stays a type variable matches any type).
- If any are found, call sites to them are recorded (no edge to the declaration is added); otherwise it is an external call (9.9).

```java
public class Job implements Runnable { public void run() {} }
public abstract class Base implements Runnable {}
public class Impl extends Base { public void run() { help(); } void help() {} }
public class Names extends ArrayList<String> {
    @Override public boolean add(String s) { return super.add(s.trim()); }
    public boolean add(int x) { return false; }
}
void run(Base b, Names names, List<String> list) {
    Runnable r = new Job();
    r.run();          // implementations of Runnable: Impl and Job
    b.run();          // Base and its subtypes: Impl
    names.add("x");
    list.add("y");    // source type implementing List<String>: add(String) of Names
}
```

- Edges created: `r.run()` → `p.Impl#run()`, → `p.Job#run()` (2). `b.run()` → `p.Impl#run()` (1). `list.add("y")` → `p.Names#add(java.lang.String)` (1; `add(int)` is not an override).
- External calls: `super.add(...)`, `s.trim()`.

An example with an `Object` receiver:

```java
public class Foo {
    @Override public boolean equals(Object other) { return false; }
    @Override public String toString() { return "foo"; }
}
void run(Object x) { Object o = new Foo(); o.equals(x); }
<T> void f(T t) { t.toString(); }
<R extends Runnable> void g(R job) { job.run(); }
```

- Edges not created: `o.equals(x)` → `p.Foo#equals(java.lang.Object)`, `t.toString()` → `p.Foo#toString()` (both external calls).
- Edges created: `g` → `p.Job#run()` (expanded with the bound `Runnable` as the receiver).

Overrides called only through the `Object` type (`toString`, `equals`, `hashCode` and so on) are unreached. They appear neither as unresolved calls nor as diagnostics. Expanding `Object` receivers to every override would make the `toString` and similar methods of almost every type reach every feature and distort allocation, hence this treatment.

## 9.6 Constructor calls

Constructor calls are not treated as virtual calls and are not expanded to subtypes (`dispatchTargetCount` is 1).

| Code | Callee |
|---|---|
| `new X(...)` (`X` a source type) | The constructor decided by the type-resolution component. A written constructor, if it is one. If the component returns a default constructor without a declaration position, the synthetic default constructor of `X` (for a record, the synthetic canonical constructor). If there is no synthetic one and `X` is a record, the compact constructor with the same number of parameters (with the signature of structure analysis). If none can be mapped, unresolved with `NOT_IN_SOURCE` (9.6.1) |
| `new X(...)` that the component cannot decide | If `X` has a synthetic default constructor (including the synthetic canonical constructor of a record) with a matching number of parameters, and no written constructor with that number of parameters, that synthetic constructor. Otherwise the fallback resolver (9.4) |
| `this(...)`, `super(...)` (the nearest enclosing type declaration is a class) | Resolved by the type-resolution component. If not decided, the fallback resolver |
| `this(...)` (the nearest enclosing type declaration is a record or an enum) | The component is not used; the fallback resolver chooses from the constructors of that type (9.6.2) |
| Constructors of local types (9.6.3) | No edge is created |
| Implicit `super()` | 9.6.4 |
| Enum constant creation | 9.6.5 |
| `X::new` | 9.8 |
| `T[]::new`, `new T[n]` | Not a call (nothing is recorded) |

A constructor chosen by the component that maps to a source method is not an external call. Constructors of JDK and dependency-JAR types are external calls.

### 9.6.1 Canonical and compact constructors of records

JavaParser does not hold compact constructors as constructors, and for `new R(...)` it returns a canonical constructor without a declaration position. This canonical constructor is mapped to the compact constructor of that record (the same signature as in structure analysis, `R#<init>(componentTypes,...)`). The choice is by type as well as by number of parameters, so it is never confused with a written constructor that has the same number of parameters but different types.

```java
public record Money(String currency, long amount) {
    public Money { Objects.requireNonNull(currency, "currency"); Validate.nonNegative(amount); }
}
public record Unit(String name, int size, boolean flag) {
    public Unit { Validate.notBlank(name); }
    public Unit(String name, int size) { this(name, size, false); }
}
public record Plain(String name, int size) {}
public record Pair(String name, int n) {
    public Pair { Mark.pair(name); }
    public Pair(int n, String name) { this(name, n); }
    public Pair(String name, long n) { this(name, (int) n); }
}
Money money()          { return new Money("JPY", 100L); }
Unit canonicalUnit()   { return new Unit("a", 1, true); }
Unit shortUnit()       { return new Unit("b", 2); }
Plain plain()          { return new Plain("p", 3); }
Pair longPair()        { return new Pair("k", 3L); }
```

- Edges created: `money` → `Money#<init>(java.lang.String,long)` (the compact constructor; 1), `Money#<init>(java.lang.String,long)` → `Validate#nonNegative(long)`.
- Edges created: `canonicalUnit` → `Unit#<init>(java.lang.String,int,boolean)`, `shortUnit` → `Unit#<init>(java.lang.String,int)`, `Unit#<init>(java.lang.String,int)` → `Unit#<init>(java.lang.String,int,boolean)` (`this(...)`).
- Edges created: `plain` → `Plain#<init>(java.lang.String,int)` (the synthetic canonical constructor).
- Edges created: only `longPair` → `Pair#<init>(java.lang.String,long)`. No edge to the compact constructor.

Component types are written as in the signatures of structure analysis (erased FQCNs, type variables as their bound or `java.lang.Object`, varargs as arrays, nested types with `$`). Example: the compact constructor of `record Bag<T>(List<T> items, T first, Holder.Tag tag, int[] sizes, String... labels)` is `Bag#<init>(java.util.List,java.lang.Object,p.Holder$Tag,int[],java.lang.String[])`.

When the component chooses a constructor of a source type that cannot be mapped to a source signature (including synthetic ones), it is not counted as an external call; it is unresolved with `NOT_IN_SOURCE`. No reason kind is added; the diagnostic text is `NOT_IN_SOURCE(unmapped source constructor <type FQCN>): <expression>`. This keeps calls to source constructors from silently mixing into external calls.

### 9.6.2 this(...) in enums and records

JavaParser looks for the callee of `this(...)` among the constructors of the nearest enclosing class (`ClassOrInterfaceDeclaration`). As a result, it wrongly resolves `this(...)` in a record or enum nested in a class to a constructor of the outer class with matching parameters (including the synthetic default constructor). When the nearest enclosing type declaration is not a class (a record or an enum), the component is not used and the fallback resolver (9.4; it chooses only among the constructors of that type whose parameter types match) is used instead. Constructors of records and enums cannot contain `super(...)`, so `super(...)` is handled only inside classes.

- If the fallback resolver cannot decide the argument types and cannot resolve the call, it is unresolved; no wrong edge is created.
- In the following forms, `this(...)` and `new` become edges to the constructors of that type itself: a top-level enum, an enum inside a class, record, interface or enum, an enum inside a record inside a class, a record inside a record or enum, a class inside an enum. If there are several constructors with the same number of parameters, edges are created only to those with matching types.
- Discarding the returned constructor after looking at its type is rejected (no callee would remain after discarding).

```java
public class Outer {
    public Outer(String name) { Mark.outer(name); }
    public Outer(String name, int rank) { Mark.outer(name); }
    public enum Color {
        RED("r"), GREEN("g", 1);
        Color(String name) { this(name, 0); }
        Color(String name, int rank) { Mark.color(name); }
    }
}
```

- Edges created: `Outer$Color#<clinit>()` → `Outer$Color#<init>(java.lang.String)`, → `Outer$Color#<init>(java.lang.String,int)` (constant creation).
- Edges created: `Outer$Color#<init>(java.lang.String)` → `Outer$Color#<init>(java.lang.String,int)` (`this(name, 0)`).
- Edges not created: `Outer$Color#<init>(java.lang.String)` → `Outer#<init>(java.lang.String,int)`.

```java
public record Shell(String name, int n) {
    public Shell(String name) { this(name, 0); }
    public record Core(String name, int n) {
        public Core { Mark.core(name); }
        public Core(String name) { this(name, 0); }
    }
}
```

- Edges created: `Shell$Core#<init>(java.lang.String)` → `Shell$Core#<init>(java.lang.String,int)`, `Shell#<init>(java.lang.String)` → `Shell#<init>(java.lang.String,int)`.
- Edges not created: `Shell$Core#<init>(java.lang.String)` → `Shell#<init>(java.lang.String,int)`.

### 9.6.3 Local types

Local classes and records declared inside a method (and the types nested in them) are not recorded as types by structure analysis; their lines and the calls inside them belong to the enclosing method (9.2.2). Therefore the following calls create no edge and are counted neither as external calls nor as unresolved calls (each leaves a debug log). Named types (including nested types) are handled as in the table of 9.6.

- Calls to methods and constructors declared by local types and anonymous classes in the source (including implicit members without a declaration position, such as the canonical constructor of a local record).
- `this(...)` inside a local record. It is not resolved, because the fallback resolver would wrongly map it to a constructor of the enclosing named type.

```java
public class Locals {
    public Locals(String name, int n) { ... }
    public static void points() {
        record Point(String name, int n) {
            Point { Mark.point(name); }
            Point(String name) { this(name, 0); }
        }
        new Point("p", 1);
        new Point("q");
    }
}
```

- Edges created: `Locals#points()` → `Mark#point(java.lang.String)` (calls inside a local record come from the enclosing method).
- Edges not created: `Locals#points()` → `Locals#<init>(java.lang.String,int)` (`this(name, 0)` is not mapped to a constructor of the enclosing class). `new Point(...)` also becomes none of an edge, an unresolved call or an external call.

### 9.6.4 Implicit super()

- From each written constructor whose first statement is not `this(...)` or `super(...)`, and from the synthetic default constructor of a class, a call site to the no-argument constructor (written or synthetic) of the superclass in the source is recorded.
- Nothing is recorded if the superclass is not in the source (`Object`, JDK or dependency-JAR classes), if the superclass has no no-argument constructor, or for enums and records (implicit superclass). It is counted neither as unresolved nor as an external call.
- The superclass is taken into account only when the type written in `extends` is a source class.

```java
class Parent { Parent() {} }
class Child extends Parent { Child() {} }
class Kid extends Parent {}
class Grand extends Kid { Grand(int a) { super(); } }
class Ext extends java.util.ArrayList<String> { Ext() {} }
```

- Edges created: `Child#<init>()` → `Parent#<init>()` (position: the constructor declaration), `Kid#<init>()` (synthetic) → `Parent#<init>()` (position: the class declaration).
- The `super()` of `Grand` is treated as a written `super(...)`: `Grand#<init>(int)` → `Kid#<init>()` (synthetic).
- Edges not created: nothing is recorded from `Ext#<init>()` to the constructor of `ArrayList`.

### 9.6.5 Enum constant creation

- An enum constant `A(1)` (including a constant with a body, `A("a") { ... }`) is a call from the enum's `E#<clinit>()` to the enum constructor with a matching number of parameters. If there is exactly one, that one; if there are 0 or 2 or more, unresolved with `AMBIGUOUS`.
- With no written constructor and no arguments, it is a call to the synthetic default constructor. With arguments, nothing is recorded.
- Calls inside the arguments of a constant are also calls from `E#<clinit>()`.

```java
public enum Top {
    ALPHA("a"), BETA("b", 2), GAMMA;
    Top(String name) { this(name, 0); }
    Top(String name, int rank) { Mark.top(name); }
    Top() { this("default"); }
}
```

- Edges created: `Top#<clinit>()` → `Top#<init>(java.lang.String)`, → `Top#<init>(java.lang.String,int)`, → `Top#<init>()`.
- Edges created: `Top#<init>(java.lang.String)` → `Top#<init>(java.lang.String,int)`, `Top#<init>()` → `Top#<init>(java.lang.String)`.

## 9.7 Implicit close() of try-with-resources

For each try-with-resources resource, one call to the no-argument `close()` of the resource's static type is recorded.

- With several resources, each resource is a separate call site. Whether there are catch or finally blocks, and the closing order, do not matter.
- The caller is the method enclosing the resource (inside a lambda, anonymous class or local class, the method enclosing it; 9.2.2).
- The position is the start of the resource node (the begin of the JavaParser node, including modifiers such as `final` and annotations). For `try (r)` and `try (this.f)`, the start of the expression.
- The static type of the resource: the declared type for the declaration form, the type of the initializer expression for `var`, and the type of the expression for `try (r)` and `try (this.f)`. For a type variable, the erased type (its bound; `java.lang.Object` if none).
- The type and `close()` are decided by the type-resolution component, and after that the call is handled by the same rules as a written `r.close()` (a virtual call with the resource as the receiver).
  - If `close()` is a source declaration, the expansion of 9.5.3 (not expanded for a final class; for an abstract method, the edge to the declaration as well).
  - If `close()` is a declaration outside the source (JDK, dependency JAR), edges to the overrides in source subtypes if there are any (9.5.4), otherwise an external call (9.9).
- When it cannot be decided:
  - If the resource type is not a reference type: `RECEIVER_UNKNOWN`.
  - If no no-argument `close()` is found in the resource type: `NOT_IN_SOURCE`.
  - If the component throws `UnsolvedSymbolException`: `NOT_IN_SOURCE` (`AMBIGUOUS` if it cannot be decided because of overlapping types).
  - Other runtime exceptions and `StackOverflowError`: `RESOLVER_ERROR`.

Alternative rejected: creating edges only when the resource type is a source type and recording nothing otherwise (the `close()` of a source resource whose supertype is a JDK type would never be reached).

```java
public class Res implements AutoCloseable {
    @Override public void close() { Util.after(); }
}
void go() throws Exception {
    try (Res r = new Res()) { Util.work(); }                 // line 4
}
```

- Edges created: `p.Use#go()` → `p.Res#close()` (`p/Use.java:4:14`, 1). A separate call site from `new Res()` (`4:22`). `p.Res#close()` → `p.Util#after()` is also created.

```java
try (final Res a = new Res(); @SuppressWarnings("all") Res b = new Res()) { ... }   // line 4
```

- Edges created: → `p.Res#close()` (`4:14`, the position of `final`), → `p.Res#close()` (`4:39`, the position of the annotation).

```java
public class Base implements AutoCloseable { public void close() {} }
public class Sub extends Base { @Override public void close() {} }
public class MyStream extends InputStream { public int read() {...} @Override public void close() {} }
public final class Sealed implements AutoCloseable { public void close() {} }
public interface Conn extends AutoCloseable { @Override void close(); }
public class SqlConn implements Conn { public void close() {} }
void go() throws Exception {
    try (Base b = new Sub()) { ... }
    try (InputStream in = new MyStream()) { ... }
    try (Sealed s = new Sealed()) { ... }
    try (Conn c = new SqlConn()) { ... }
}
```

- Edges created: the `Base` resource → `p.Base#close()`, → `p.Sub#close()` (2).
- Edges created: the `InputStream` resource → `p.MyStream#close()` (1; the JDK `close()` is expanded to the override in a source subtype).
- Edges created: the `Sealed` resource → `p.Sealed#close()` (1; a final class is not expanded).
- Edges created: the `Conn` resource → `p.Conn#close()`, → `p.SqlConn#close()` (2; the abstract method declaration and the implementation).

```java
try (StringReader r = new StringReader("x")) {}
void go(org.missing.Thing source) throws Exception { try (Thing t = source) { ... } }
```

- `StringReader#close()` is counted as one external call (neither an edge nor unresolved).
- `Thing t = source` is unresolved with `NOT_IN_SOURCE` (the expression text is `Thing t = source`).

## 9.8 Method references and lambdas

- Calls inside lambdas, anonymous classes and method references are calls from the method enclosing them (9.2.2), so that reach is not broken. A lambda itself is not a call site.
- A method reference such as `X::m` is resolved to one target from the functional type it is assigned to, by the type-resolution component. If resolved, it is treated like a method call (including the expansion and edge to the declaration of 9.5; `super::m` is not expanded).
- If not resolved, it is unresolved with `AMBIGUOUS` when there is an overlap of types (9.3.1) or the receiver is known (`this`, `super`, a type expression, the name of a source type), and otherwise with `RECEIVER_UNKNOWN`. It is never guessed by name.
- Calls to members of anonymous and local classes create neither an edge nor an unresolved call (9.6.3). Implementations in anonymous and local classes are not included among override callees (they are not recorded as types; their lines and calls are followed as part of the enclosing method).

**`X::new`**:

1. If the receiver is not a type expression: `RECEIVER_UNKNOWN`. For an array type (`T[]::new`), nothing is recorded.
2. The type is decided by the component. If it is not a reference type declaration: `RECEIVER_UNKNOWN`. If it is not found: `NOT_IN_SOURCE` (`AMBIGUOUS` for an overlap of types). Other failures of the component: `RESOLVER_ERROR`.
3. For a JDK or dependency-JAR type: an external call.
4. For a source type: a call to `X#<init>(...)`, choosing one of the type's constructors (written, compact or synthetic). Using the parameters of the functional type's method (with type arguments substituted and erased; a bounded wildcard as its bound): if exactly one constructor has the right number of parameters, that one; if several, the one with the same parameter types if there is exactly one; otherwise the one that fits with boxing if there is exactly one. The functional type is obtained from the component, or, if it cannot be, from the written type (variable declaration, cast). If the functional type is unknown, a constructor is chosen only when the type has exactly one.
5. If not decided: `AMBIGUOUS`. Varargs constructors are never chosen (matching is by number of parameters).

```java
public class A { public A() { init(); } void init() {} }
public class B {}
public record Pt(int x) {}
public class C { public C(int a) {} public C(String s) {} }
void run() {
    Supplier<A> a = A::new;
    Supplier<B> b = B::new;
    Function<Integer, Pt> pt = Pt::new;
    Supplier<List<String>> list = ArrayList::new;
    Function<String, C> c = C::new;
    Stream.of(1, 2).map(C::new).toList();
    Function<Integer, String[]> array = String[]::new;
    Supplier<Missing> missing = Missing::new;      // Missing is a type that exists nowhere
}
```

- Edges created: → `p.A#<init>()`, → `p.B#<init>()` (synthetic), → `p.Pt#<init>(int)` (synthetic canonical), → `p.C#<init>(java.lang.String)`, → `p.C#<init>(int)` (`Integer` fits `int` by boxing). `p.A#<init>()` → `p.A#init()` is also created.
- External calls: `ArrayList::new`, `Stream.of`, `map`, `toList`.
- Edges not created: `String[]::new` (not a call). `Missing::new` is unresolved with `NOT_IN_SOURCE`.

```java
public void run(List<String> ids) {
    ids.forEach(id -> service.validate(id));
    ids.forEach(this::process);
}
void process(String id) {}
```

- Edges created: `run` → `p.Service#validate(java.lang.String)`, `run` → `p.Batch#process(java.lang.String)`. The two `forEach` calls are external calls.

## 9.9 External calls

A call whose callee is decided but maps to neither a source method nor a synthetic method, and has nothing to expand to in the source (9.5.4), is an external call. This covers methods and constructors of the JDK and dependency JARs, and implicit members of source types (record component accessors, an enum's `values()` and `valueOf(String)` and so on).

- External calls are only counted; they are not used for reachability and are not made unresolved. They are not written as call sites either.
- The count is 1 per expression (not multiplied by the number of initialiser callers).
- The count is not written to the output files; it appears only in the `--verbose` log ([Command Line](05-cli.md)).
- Constructors of source types are never external calls (9.6.1).

**Dynamic calls**: if the callee is one of the following, it is not an external call even if it resolves outside the source; it is unresolved with `DYNAMIC`. This list is fixed together with the ruleset version (`rulesetVersion`; [Input Formats](06-inputs.md)), and changing the list means changing the ruleset version.

- `java.lang.reflect.Method#invoke`
- `java.lang.reflect.Constructor#newInstance`
- `java.lang.Class#newInstance`
- `java.lang.Class#forName`
- `java.lang.invoke.MethodHandle#invoke`, `#invokeExact`, `#invokeWithArguments`

```java
public class Dyn {
    private org.external.Client client;
    public void run() throws Exception {
        Class<?> type = Class.forName("a.Dyn");
        type.getMethod("run").invoke(this);
        client.send();
        Factory.create().start();      // Factory is a type in org.external
    }
}
```

Unresolved (without dependency JARs): `DYNAMIC Class.forName("a.Dyn")`, `DYNAMIC type.getMethod("run").invoke(this)`, `NOT_IN_SOURCE client.send()`, `NOT_IN_SOURCE Factory.create()`, `RECEIVER_UNKNOWN Factory.create().start()`. `type.getMethod("run")` is an external call.

## 9.10 Unresolved reasons

| Reason | Diagnostic severity | Conditions |
|---|---|---|
| `NOT_IN_SOURCE` | INFO | The receiver or argument type is in neither the source, the JDK nor the dependency JARs (e.g. an external library when no dependency JARs are given). In the fallback resolver: the receiver type is not a source type, there is no candidate (e.g. an implicit constructor), or `super(...)` has no parent. The type of `X::new` is not found. A call resolved to a constructor of a source type that cannot be mapped to a source signature. The receiver type is known to the component but an argument type is not found |
| `AMBIGUOUS` | WARNING | A source FQCN cannot be decided to one type. In the fallback resolver: an argument type is unknown, or the candidates cannot be narrowed to one. An enum constant without exactly one constructor with a matching number of parameters. A method reference or `X::new` that cannot be decided to one target (the receiver is known) |
| `RECEIVER_UNKNOWN` | WARNING | The receiver type is unknown (both to the fallback resolver and to the component). The receiver of a method reference is unknown. The receiver of `X::new` is not a type expression or has no type declaration. The resource type is not a reference type |
| `NO_IMPLEMENTATION` | WARNING | Dispatch expansion found no callee with a body (except the cases of 9.5.3 step 6). If the callee is an abstract method, the same call site also has an edge to the declaration |
| `DYNAMIC` | WARNING | The callee is in the list of dynamic calls of 9.9 |
| `RESOLVER_ERROR` | WARNING | A `StackOverflowError` occurred inside the component. The component threw an exception other than `UnsolvedSymbolException` and the fallback resolver also could not decide. The component failed in the processing after the callee was decided. The receiver type is known to the component, but the fallback resolver does not know the receiver, and all argument types are found |
| `NOT_SUPPORTED_YET` | — | An intermediate value of the fallback resolver. Never produced as a final reason |

The reason enumeration has the seven values above. `NOT_SUPPORTED_YET` is defined as a value, but it is guaranteed never to be produced as a final reason.

For an expression whose callee the component could not decide, the reason is decided in this order.

1. A method reference: as in 9.8 (`AMBIGUOUS` or `RECEIVER_UNKNOWN`).
2. An overlap of types (not decidable by module): `AMBIGUOUS`. The fallback resolver is not used, because it looks up by FQCN only.
3. `new` decided to a synthetic constructor (row 2 of the table of 9.6): a call site to it.
4. The fallback resolver decides it: that callee (including the expansion of 9.5).
5. Otherwise: `RESOLVER_ERROR` if the component's exception is other than `UnsolvedSymbolException`. If the fallback reason is `NOT_SUPPORTED_YET`: `NOT_IN_SOURCE` if the receiver type is decided, `RECEIVER_UNKNOWN` if not. Otherwise the fallback reason (`RECEIVER_UNKNOWN` if there is no reason).
6. If step 5 gives `RECEIVER_UNKNOWN`, the expression is a method call with a written receiver, and the component knows the receiver type (the type of the receiver expression can be computed, or the receiver is a method call whose declaration is decided): `NOT_IN_SOURCE` if even one argument type is not found, otherwise `RESOLVER_ERROR`.

A call whose receiver type is still unknown after exhausting type resolution is not guessed; it is recorded as unresolved with a reason and is not used for reachability.

```java
void run(List<Shape> shapes, StringBuilder text) {
    text.append(Lib.name());        // org.lib.Lib is a type that is not found
    Lib.create().start();
}
```

- `NOT_IN_SOURCE text.append(Lib.name())` (the receiver `StringBuilder` is known, but an argument type is not found), `NOT_IN_SOURCE Lib.name()`, `NOT_IN_SOURCE Lib.create()`, `RECEIVER_UNKNOWN Lib.create().start()` (the receiver is the return value of a type that is not found, so it really is unknown).

**Records and diagnostics**:

- One unresolved call is recorded per caller, with one `CALL_UNRESOLVED` diagnostic each ([Diagnostics](15-diagnostics.md)). The severity is INFO for `NOT_IN_SOURCE` and WARNING otherwise.
- The diagnostic text is `<reason>: <expression>`. For `RESOLVER_ERROR` when the causing exception is known, it is `RESOLVER_ERROR(<exception simple class name>): <expression>` (the full name if the simple name is empty), so that failures of the component can be told from exceptions caused by bugs in the tool. For a source constructor that cannot be mapped, it is `NOT_IN_SOURCE(unmapped source constructor <type FQCN>): <expression>`. The text in parentheses appears only in the diagnostic text and adds no output item.
- The expression text (`expressionText`) is built from the tokens of the syntax tree (recursive printing is not used, even for deep expressions). Whitespace and comments are collapsed to one space, leading and trailing whitespace is removed, the text is cut at about 1,000 characters, and then the display processing for untrusted input (`DisplayText`; up to 200 code points; [Non-Functional Requirements](16-non-functional.md)) is applied. Without a token range, it is the name of the node kind.

## 9.11 Resolution cache and limits

- Each call expression is resolved once and recorded per caller (an initialiser expression is not resolved again for each caller).
- `ResolutionCache` keeps "type → its subtypes" and "(start type, method declaration) → methods that actually run" for the duration of one run. Tests check that the same thing is never computed twice (by counting the computations).
- The results of expansion of methods outside the source, the supertypes of types outside the source, the supertypes of source types (with type arguments substituted), and type argument substitution are also kept for the duration of one run.
- Type-name resolution results (including failures) are kept by passing fsa's own table, holding strong references, to the `CombinedTypeSolver`. With JavaParser's default table (`WeakHashMap`), entries disappear and the same names are resolved again. Names that occur several times in the source are not cached, because the result depends on the caller's module.
- The tables have no size limit. They are kept only for the duration of one run and released when the run ends. At the end of the run, the static tables of the resolution component are released (9.3.2).
- **Order**: at the end, call sites are sorted by `relativePath`, `line`, `column`, `callee`, `caller`, and unresolved calls by `relativePath`, `line`, `column`, `caller`. The result does not depend on the internal order of the type-resolution component (`HashMap` and so on) or the order of entries in JARs; the same input produces the same graph.

## 9.12 Plug-in point CallEdgeContributor

So that rules can later be added to supplement calls that type resolution alone cannot follow, such as `Stream`, `Optional`, and Spring templates and listeners, there is a plug-in point (`CallEdgeContributor`).

```java
public interface CallEdgeContributor {
    List<CallSite> contribute(StructureResult structure, CallGraph graph);
}
```

- Contributors are registered with `CallGraphBuilder.create(List<CallEdgeContributor>)` and called in registration order. `graph` is the graph built from the source plus the results of the contributors registered before.
- Of the returned call sites, only those whose caller and callee are source methods (including synthetic ones) and whose (`callSiteId`, `caller`, `callee`) does not exist yet are added.
- Others are discarded with a `CONTRIBUTION_IGNORED` (INFO) diagnostic. The diagnostic text is `contributed call <callSiteId> <caller> -> <callee> was ignored: <reason>`, where the reason is one of `caller is not a source method`, `callee is not a source method`, `call site already exists`.
- After adding, everything is sorted again in the order of 9.11.
- No `CallEdgeContributor` is registered in the production configuration (`CallGraphBuilder.create(List.of())`). Therefore `CONTRIBUTION_IGNORED` never occurs. The plug-in point is checked by tests.

## 9.13 Unsupported forms and limitations

The following forms are not supported, and their results follow the rules above. They are also described in the user-facing documents (README, report guide).

- **Types of enum constant bodies**: no edge is created from the members of a body type (`E$C`) to the enum's `E#<clinit>()` (in [Reachability](10-reach.md), edges to `<clinit>` come only from members of the type that has the `<clinit>()`).
- **`Object` receivers**: overrides called only through the `Object` type are unreached (9.5.4).
- **JDK version**: JDK types are resolved with the API of the running JDK 25. Even if the analysed project uses an older Java version, methods are treated as those that exist in JDK 25.
- **Widening primitive conversions**: the fallback resolver does not handle `int` → `long` and so on, and makes them `AMBIGUOUS`. `Type::new` never chooses varargs constructors.
- **Implicit record accessors**: record component accessors are not synthesised, so even when one implements an interface method (such as the record component `line` implementing `Node#line()` of a sealed interface), it is treated as having no implementing method in the source, and the edge to the declaration and `NO_IMPLEMENTATION` are recorded.
- **Forms the component cannot handle**: forms that the chosen JavaParser symbol solver cannot handle remain as `RESOLVER_ERROR`. Examples: type inference that ends in `ResolvedLambdaConstraintType`, expressions inside lambda bodies or `switch` `yield`, type inference of long chains such as `Comparator.comparing(...).thenComparing(...)`, method references involving type variables, `MethodAmbiguityException`, `ConcurrentModificationException` inside the component, and calls with a conditional expression as an argument.
- **Type inference of lambda parameters**: when it fails, calls with that parameter as the receiver are unresolved with `RECEIVER_UNKNOWN`, and `new` inside the lambda with `NOT_IN_SOURCE`. When the functional type of a method reference cannot be decided, it is `AMBIGUOUS`.
- **Local enums**: an enum declared inside a method cannot be parsed, and the file becomes unparsed ([Project Scanning and Line Measurement](07-scan-and-measure.md)).
