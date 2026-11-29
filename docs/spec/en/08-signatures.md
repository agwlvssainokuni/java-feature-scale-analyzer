# 8. Structure and Method Signatures

[Contents](00-README.md)

This chapter specifies the rules for collecting types and methods from each parsed file and for representing a method as a unique string (its signature). Signatures are used throughout: matching against entry point selectors ([chapter 6](06-inputs.md)), the call graph ([chapter 9](09-call-graph.md)), reachability ([chapter 10](10-reach.md)), allocation ([chapter 11](11-allocation.md)) and the outputs ([chapter 12](12-outputs.md)). Method ranges and line attribution are specified in [chapter 7](07-scan-and-measure.md).

## 8.1 Structure analysis flow

`StructureAnalyzer` sorts the files by relative path in lexicographic order and processes them in the following order.

1. **First pass (all files)**: each file is parsed (the files that cannot be parsed in 7.11 become unparsed here). From all type declarations of the parsed files, the list of source type names is built. This list also contains local classes and records, which are not recorded, in the form `OuterType$Name`.
2. **Second pass (per file)**: using type name resolution (8.3), the declarations treated as methods (7.9) are collected, their ranges and line attribution (7.10) are decided, and the type information (8.4) is collected.
3. **After all files**: the Spring marks (8.7) are decided, overlapping type FQCNs (8.6) are distinguished, and the type information is fixed. Then overlapping method signatures are distinguished, implicit roles (8.8) are assigned, and the methods are fixed.

- Parsing and syntax tree walking run on the dedicated thread of 7.11.
- The syntax tree of each file is built only once in a run and is reused by the call graph.
- Dependency JARs are not used in this chapter (they are used for call resolution in [chapter 9](09-call-graph.md)).

## 8.2 Signature form

A method is represented in the canonical form `declaringType#name(type1,type2,...)`, with no whitespace and the parameter types joined by commas. Equality and order of signatures follow the lexicographic order of this string (Java `String#compareTo`). No part of a signature may be empty, and a signature may not contain whitespace characters.

| Part | Form |
|---|---|
| `declaringType` | The FQCN of the declaring type. Nested types are separated by `$` (`cherry.app.Outer$Inner`). Types in the unnamed package use the simple name |
| Methods inside an enum constant body | `declaringType` is `EnumFQCN$CONSTANT_NAME` (e.g. `a.b.Op$PLUS`) |
| `name` | The method name. Constructors and compact constructors are `<init>`. The static initialiser (synthetic; 8.9) is `<clinit>` |
| Parameter types | The FQCN with type arguments erased (`List<String>` is `java.util.List`; nested types with `$`). Primitives as they are. Arrays end with `[]` |
| Varargs | Treated as an array (`String...` is `java.lang.String[]`; one `[]` is added) |
| Type-variable parameters | The first bound with its type arguments erased. `java.lang.Object` if there is no bound |
| Compact constructor parameters | The record component types (written by the same rules; the same holds for generic types, type variables, arrays, nested types and varargs components) |
| Annotation type elements | No parameters (`name()`) |

Examples:

| Declaration | Signature |
|---|---|
| `package a; class C { void m(java.util.List<String> xs, int... n) }` | `a.C#m(java.util.List,int[])` |
| `package a; class Outer { class Inner { Inner(String s) } }` | `a.Outer$Inner#<init>(java.lang.String)` |
| `package a; record R<T extends Number>(java.util.Map.Entry<String, T> e, T... ts) { R { } }` | `a.R#<init>(java.util.Map$Entry,java.lang.Number[])` |
| `package a; @interface Tag { String value() default ""; }` | `a.Tag#value()` |

- In the selectors of the definition files, varargs are written with `[]`, not `...` ([chapter 6](06-inputs.md)).

## 8.3 Type name resolution (without dependency JARs)

Type names written in signature parameter types, annotations and supertypes are turned into FQCNs without dependency JARs, using only the list of source type names (8.1) and the running JDK (`TypeNameResolver`). They are looked up in the following order, and the first match wins. If nothing matches, the name is kept as written.

1. **Type variables**: if the name is a type variable of the enclosing method, constructor or type, its first bound (8.2).
2. **Enclosing types** (inner to outer): `EnclosingType$Name` if it is a source type. If the name is the name of the enclosing type itself, that type.
3. **Top-level types in the same file**.
4. **Single-type imports** (non-static). If the imported name is a nested type, it is converted to source or JDK form (`$` separators).
5. **Source types in the same package**.
6. **`java.lang.<Name>`**: if it exists in the running JDK.
7. **On-demand imports** (`pkg.*`, non-static) where `pkg.<Name>` is a source type.
8. **Guess**: if there is exactly one on-demand import and the name starts with an upper-case letter, `pkg.<Name>` (in `$` form if it is a nested JDK type). The upper-case restriction keeps variable names and the leading package name of fully qualified names from becoming types.

- JDK types are not looked up for on-demand imports (except the guess of step 8).
- A qualified name (`Map.Entry`) is resolved by resolving its first name in the order above and joining the rest with `$` as nested types (`java.util.Map$Entry`).
- A fully qualified name whose first name does not resolve (such as `java.util.Map.Entry`) is converted to `$` form if it is a nested source or JDK type, and kept as written otherwise.
- Primitives and arrays of primitives stay as they are.
- Whether a type exists in the JDK is decided by looking it up with the platform class loader of the running JDK, without initialising the class. The Java version of the analysed project does not matter.

### Alternatives rejected

| Decision | Alternatives rejected | Reason |
|---|---|---|
| Names are decided from the source and the JDK only, without dependency JARs | Deciding signatures with dependency-JAR type resolution | Signatures are the keys of entry point selectors and of the outputs; they must not change depending on whether dependency JARs are given |
| The guess (step 8) applies only when there is one on-demand import and the name starts with an upper-case letter | Guessing for every name / never guessing | Supports code that uses dependency-JAR types through `import pkg.*`, without mistaking variable or package names for types |

## 8.4 Type records

Recorded types are top-level types, named nested types (including those inside enum constant bodies) and enum constant bodies. Local classes, local records and anonymous classes are not recorded.

| Item | Content |
|---|---|
| `fqcn` | The FQCN in the form of 8.2. An enum constant body is `EnumFQCN$CONSTANT_NAME`. Unique within a run (overlaps are distinguished by 8.6) |
| `relativePath` | The file that declares it |
| `kind` | `CLASS`, `INTERFACE`, `ENUM`, `RECORD`, `ANNOTATION`, `ENUM_CONSTANT_BODY` |
| `annotations` | The FQCNs of the type's annotations (resolved by 8.3, in written order) |
| `supertypes` | The FQCNs of the supertypes (resolved by 8.3, type arguments erased). For classes and interfaces, the `extends` types, then the `implements` types. For enums and records, the `implements` types. For an enum constant body, `[EnumFQCN]` |
| `isInterface` | true for an interface or an annotation type |
| `isSpringComponent` | true if the type's annotations include at least one Spring mark (8.7) |
| `enclosingType` | For a nested type (including an enum constant body), the FQCN of the outer type (the name after distinguishing). null for a top-level type |

- The list of types is sorted by `fqcn` in lexicographic order.
- The recorded type information is used by the class-granularity rules of the platform definition ([chapter 11](11-allocation.md)), call resolution and expansion to overrides ([chapter 9](09-call-graph.md)), and entry point candidates ([chapter 14](14-suggest-entrypoints.md)).

## 8.5 Method records

For each declaration treated as a method (7.9), the following is recorded.

| Item | Content |
|---|---|
| `signature` | The signature of 8.2. Unique within a run (overlaps are distinguished by 8.6) |
| `declaringType` | The declaring type (the name after distinguishing) |
| `relativePath` | The file that declares it |
| `startLine`, `endLine` | The syntactic range (7.9). `1 ≤ startLine ≤ endLine` |
| `inMethod` | The lines attributed to this method (code, comment, blank; 7.10) |
| `annotations` | The FQCNs of the method's annotations (resolved by 8.3, in written order) |
| `implicitRole` | The implicit role (8.8) |
| `kind` | `METHOD`, `CONSTRUCTOR`, `COMPACT_CONSTRUCTOR`, `ANNOTATION_ELEMENT` |
| `hasBody` | Whether it has a body (false for `abstract` methods, abstract interface methods, `native` methods and annotation type elements) |
| `isStatic` | Whether it is `static` |

- The list of methods is sorted by `signature` in lexicographic order. Synthetic methods (8.9) are not included.

## 8.6 Distinguishing overlaps

When several types have the same FQCN, or several methods have the same signature (for example, the same class in two modules), the later ones are distinguished so that they are unique within a run.

1. **Types**: if several types have the same FQCN, they are sorted by relative path and start line, and the FQCN of the second and later types becomes `FQCN@<relativePath>:<startLine>`. The `declaringType` of that type's methods gets the same name. A `DUPLICATE_SIGNATURE` warning is recorded per type.
2. **Methods**: if several methods still have the same signature after the types are distinguished, they are sorted by relative path, start line and start column, and the `declaringType` of the second and later methods becomes `Type@<relativePath>:<startLine>`. A `DUPLICATE_SIGNATURE` warning is recorded in the same way.
3. Whitespace characters (characters for which `Character.isWhitespace` or `Character.isSpaceChar` is true) in the relative path used for distinguishing become `%XX` (two upper-case hex digits), because signatures cannot contain whitespace.
4. Distinguished methods (including those whose signature changed because their type was distinguished) never match an entry point selector (with or without a parameter list). Their lines are counted like those of any other method.

- If signatures still overlap after distinguishing, it is an internal error (exit code 3).

## 8.7 Spring marks

So that Spring components can be recognised without dependency JARs, the decision is made by the FQCN of annotations (resolved by 8.3).

The standard marks are these nine.

| Package | Annotations |
|---|---|
| `org.springframework.stereotype` | `Component`, `Service`, `Repository`, `Controller` |
| `org.springframework.web.bind.annotation` | `RestController`, `ControllerAdvice`, `RestControllerAdvice` |
| `org.springframework.context.annotation` | `Configuration` |
| `org.springframework.boot.autoconfigure` | `SpringBootApplication` |

- Annotation types in the analysed source that carry a mark (standard or custom) are also marks, transitively (custom composed annotations). Marks are added until no more are found.
- A type whose annotations include at least one mark is a Spring component (`isSpringComponent`).

## 8.8 Implicit role (implicitRole)

Each method gets one implicit role: the first that applies, looking at the table below from the top (`ENTRY_POINT` > `INJECT_CONSTRUCTOR` > `GETTER_SETTER` > `NORMAL`).

| Role | Condition |
|---|---|
| `ENTRY_POINT` | Matches an entry point selector of any feature (except distinguished methods). Assigned when the methods are recorded. Not assigned by `suggest-entrypoints` |
| `INJECT_CONSTRUCTOR` | A constructor or compact constructor where (a) the declaring type is a Spring component (8.7) and it has at least one parameter, or (b) it is annotated with `org.springframework.beans.factory.annotation.Autowired`. A compact constructor "has parameters" if the record has at least one component |
| `GETTER_SETTER` | Of kind `METHOD`, not `static`, and a getter or setter (below) |
| `NORMAL` | Anything else |

GETTER_SETTER is decided strictly, by the name and the shape of the body.

- **Getter**:
  - The name is `get` + an upper-case letter, or `is` + an upper-case letter with a `boolean` or `java.lang.Boolean` return type.
  - No parameters, and the return type is not `void`.
  - The body is exactly one statement, `return x;` or `return this.x;`, where x is a field of the declaring type or a record component.
- **Setter**:
  - The name is `set` + an upper-case letter.
  - One parameter, and the return type is `void`.
  - The body is exactly one statement, `this.x = p;` or `x = p;` (simple assignment `=`), where x is a field of the declaring type and p is the parameter. The form `x = p;` where x has the same name as the parameter (an assignment to the parameter) does not apply.
- The following are `NORMAL`: fluent setters (containing `return this;`), setters that convert the argument before storing it, methods containing other statements such as logging, `is*` methods returning something other than boolean, and `static` methods.

Implicit roles are used by the "implicit class fallback" of reachability ([chapter 10](10-reach.md)).

### Alternatives rejected

| Decision | Alternatives rejected | Reason |
|---|---|---|
| GETTER_SETTER is decided strictly | Deciding by the name only / checking the body shape loosely | Treating a method that does processing as a simple accessor changes where its lines go through the implicit class fallback. A missed accessor only stays NORMAL, which is safe |
| Spring marks extend transitively to composed annotations in the source | Looking only at the standard marks | INJECT_CONSTRUCTOR can be recognised without dependency JARs even in projects that use their own stereotypes |

## 8.9 Synthetic methods

Of the methods that are not written in the source but are needed as call targets, only the following are added as synthetic methods (`SyntheticMethods`). None are added to enum constant bodies.

| Synthetic method | When it is added |
|---|---|
| Default constructor `X#<init>()` | A class (not an interface) or an enum with no written constructor |
| Canonical constructor `X#<init>(componentTypes,...)` | A record with no written constructor (including a compact constructor) of the same signature. The component types are written by the rules of 8.2 (a varargs component as an array) |
| Static initialiser `X#<clinit>()` | A type with any of a static field initialiser (including an interface field initialiser), a static initializer block, or enum constants |

- Synthetic methods have no lines. They do not appear in the method records (`methods.jsonl`), the reach records (`reach.jsonl`) or the list of unreached methods.
- Synthetic methods do appear as callers and callees of call sites and in shortest reach paths (`shortestPath`) ([chapter 9](09-call-graph.md), [chapter 10](10-reach.md)). For example, `new` of a record with no written constructor becomes an edge to the synthetic canonical constructor and is not unresolved.
- Record component accessors and implicit enum members such as `values()` and `valueOf(String)` are not synthesised. Calls to them are counted as external calls ([chapter 9](09-call-graph.md)).
