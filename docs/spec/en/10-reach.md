# 10. Reachability

[Contents](00-README.md)

This chapter specifies the rules that decide, per feature, which methods are reached, from the call graph ([Call Graph](09-call-graph.md)) and the feature definitions (the entry point definition; [Input Formats](06-inputs.md)). The result is the input of allocation ([Allocation and Reconciliation](11-allocation.md)) and is written as `reach.jsonl` ([Outputs](12-outputs.md)).

## 10.1 Role and overall flow

- For each feature, method calls are followed directly and transitively from the entry points, and the list of reached methods is built. Even with recursion or cycles, each method is counted as reached only once.
- For each (feature, method) pair, one reach kind (`reachKind`), the number of calls within that feature (`callCount`) and the shortest path from an entry point (`shortestPath`) are recorded.
- Methods reached by no feature are "unreached" (they go to the `UNREACHED` bucket in allocation).
- As reach information, fsa outputs both the "caller → callee" pairs per call site (with file and line; the call sites of chapter 9; used to count and verify the `CALL_COUNT` weights) and one shortest path to each method (used to explain the reasons for differences). Not every path is output.
  - Alternatives rejected: outputting every path (the number of paths explodes and cannot coexist with the performance targets); outputting only shortest paths (call sites cannot be counted); outputting only edges (why a method was reached cannot be explained).
- Reachability analysis runs on the main thread (it does not use syntax trees).
- The maps "caller → list of call sites" and "caller → list of successors" are built only once and reused for all features. The candidates of the implicit class fallback are also decided only once for the whole graph (10.5). The breadth-first traversal of each feature takes time proportional to the methods that feature reaches and their edges.

Input and output (`ReachabilityAnalyzer#analyze(CallGraph, StructureResult, List<FeatureDefinition>)` → `ReachResult`):

| Item | Content |
|---|---|
| `reaches` | The list of reach records (`FeatureReach`), in `featureId`, `signature` order |
| `unreachedMethods` | Unreached methods, in lexicographic order of signature |
| `diagnostics` | Diagnostics (reachability analysis itself produces none) |

## 10.2 Matching entry points

For each feature, each selector (`MethodSelector`; the syntax is in [Input Formats](06-inputs.md)) is matched against the source methods.

- Only source methods are matched; synthetic methods are not. Methods distinguished as overlaps (those whose declaring type is `Type@<relativePath>:<startLine>`; [Structure and Method Signatures](08-signatures.md)) never match either.
- The declaring type and the method name must be exactly equal.
- A selector with a parameter list must have exactly the same list of parameter types. A selector without one matches every overload of that name (for a constructor `#<init>`, every constructor).
- The matched methods are the entry points of that feature (distance 0, `ENTRY_POINT`). If a feature has several entry points, they are all at distance 0. One method may be an entry point of several features.
- For a selector that matches no method, `analyze` records an `ENTRYPOINT_NOT_FOUND` warning and also writes it to standard error ([Diagnostics](15-diagnostics.md)). Analysis of the feature's other entry points and of the other features continues. A feature with no matched entry point reaches nothing. This treatment is checked by end-to-end tests ([Development Practices and Testing](19-development.md)).

## 10.3 Breadth-first traversal

The following is done for each feature (`BreadthFirstReachabilityAnalyzer`).

1. The queue is a priority queue ordered by "distance, then lexicographic order of signature", and the entry points are put in at distance 0.
2. For method m taken from the queue, its "successors" are examined in lexicographic order of signature. A successor not yet reached is added with distance = m's distance + 1, predecessor = m and kind `DIRECT`, and queued. The successors are the following (duplicates merged into one).
   - The callees (including synthetic methods) of the call sites whose caller is m.
   - If m is not a `<clinit>` and m's declaring type has an `X#<clinit>()` (a synthetic method), that method. Using a member of a class (including synthetic ones) runs the static initialisation of that class.
   - If m is an `X#<clinit>()`, the `<clinit>()` of its superclass in the source. Class initialisation runs from the parent. The superclass is taken into account only when `X` is a class or an enum constant body and the first entry of `supertypes` of its type record (the `extends` type) is a source class (neither an interface nor an annotation type). The `<clinit>()` of interfaces is not included in this edge.
3. When the queue is empty, the methods to add by the implicit class fallback (10.5) are decided at once, added and queued, and step 2 continues. This repeats until nothing more is added.

The two kinds of edges to `<clinit>()` are length-1 edges that are only followed, without creating call sites (they are not counted in `callCount`). Synthetic methods are also followed, so a shortest path may contain synthetic methods along the way.

Because methods at the same distance are processed in lexicographic order of signature, the predecessor is "the lexicographically smallest signature among the callers at distance minus one". Distance and predecessor are decided when a method is first added and never change afterwards. A method already followed is never followed again, so the traversal terminates even with recursion and cycles.

```mermaid
flowchart LR
  S[Put the entry points in the queue at distance 0] --> T[Traverse breadth-first until the queue is empty]
  T --> L{Anything to add by the implicit class fallback?}
  L -- yes --> A[Add them at once and queue them] --> T
  L -- no --> R[Build the records]
```

Text description: put the entry points in the queue → traverse until the queue is empty → if the implicit class fallback has anything to add, add it at once and continue the traversal → when nothing is left, build the reach records.

## 10.4 Reach records

For each source method (excluding synthetic ones) reached by a feature, one record is written (`FeatureReach`). Synthetic methods have no lines and are not recorded.

| Item | Content |
|---|---|
| `featureId` | The feature ID |
| `signature` | The signature of the reached method |
| `reachKind` | The kind when first added: `ENTRY_POINT` (entry point), `DIRECT` (via a call site or a `<clinit>()` edge), `IMPLICIT_CLASS_FALLBACK` (added by the implicit class fallback) |
| `callCount` | The number of call-site records whose caller was reached by the feature (including synthetic methods and linked methods) and whose callee is this method (0 or more) |
| `shortestPath` | The signatures from the entry point to this method (the predecessors followed back to the entry point, in reverse). It starts with the entry point and ends with this method. For an entry point itself, it is just that method. It may contain synthetic methods along the way |

- **Kind precedence**: when several kinds apply to one pair, the first in the order `ENTRY_POINT` > `DIRECT` > `IMPLICIT_CLASS_FALLBACK` is taken. An entry point is `ENTRY_POINT` even if other methods call it, and its path is just itself. The kind is decided when the method is first added, and this order follows naturally from the traversal (entry points are put in first, and links are made only after the breadth-first traversal is done).
- **callCount**: an expression with several callees (the dispatch expansion of chapter 9) counts once for each callee. When the same expression has several callers (initialiser expressions), it counts once per record of a reached caller. Not necessarily 0 for an entry point. Call sites from callers that are not reached are not counted.
- Records are in `featureId`, `signature` order.
- **Unreached**: source methods (excluding synthetic ones) that are in no reach record of any feature are unreached, sorted in lexicographic order of signature. A method called from nowhere appears neither in reach records nor as a callee.
- Edges to abstract method declarations and the callees of implicit `close()` (chapter 9) are also reached through edges. The declaration lines are called, so they go to the feature as reached. The lines of a compact constructor go to the feature that calls `new` as a `DIRECT` reach.

Example 1: call count.

```text
entry → target (2 call sites)
outsider → target (1 call site; outsider is not reached)
entry point: entry
```

- `callCount` of `target` is 2, and `callCount` of `entry` is 0.

Example 2: two entry points.

```text
one → shared, two → shared
entry points: one and two
```

- The path of `shared` is `one` → `shared` (`one` is smaller in lexicographic order of signature), and `callCount` is 2.

## 10.5 Implicit class fallback (IMPLICIT_CLASS_FALLBACK)

Getters, setters and DI constructors that have no caller in the source because frameworks call them are linked to the features that use the same class (`ImplicitLinker`).

Alternatives rejected: sending them to the platform bucket (they would drop out of the size of the features that use the class); switching by a setting (not needed in the first version).

1. **Candidates** (decided only once for the whole graph): methods whose implicit role (`implicitRole`; [Structure and Method Signatures](08-signatures.md)) is `GETTER_SETTER` or `INJECT_CONSTRUCTOR`, and that are the callee of no call site in the whole graph except calls from themselves. A method that has a caller somewhere is not a candidate, even if that caller is not reached.
2. **When they are added** (per feature, step 3 of 10.3): for each declaring type (the same `declaringType`; a nested type is treated as a different class) that has candidates not yet reached, if this feature has reached any other method of that type (excluding synthetic ones) as `ENTRY_POINT` or `DIRECT`, those candidates are added as `IMPLICIT_CLASS_FALLBACK`. A method added only by a link does not mark its type as reached.
   - Distance = the smallest distance among that type's `ENTRY_POINT` and `DIRECT` methods + 1.
   - Predecessor = the lexicographically smallest signature among those with the smallest distance.
   - Distances and predecessors are decided at once from the state before adding. Methods are added in lexicographic order of signature.
3. The calls inside linked methods are also followed for that feature (their callees are `DIRECT`). If a class is newly reached, linking repeats, until nothing more is added.
4. If no feature reaches the type, its candidates stay unreached.

Example 1: a DI constructor and a getter.

```java
@RestController
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }
    public void order() { service.place(); }
}
@Service
public class OrderService {
    private final OrderRepository repository;
    private String name;
    public OrderService(OrderRepository repository) { this.repository = repository; }
    public void place() {}
    public String getName() { return name; }
}
public class Report {
    private String title;
    public String getTitle() { return title; }
}
```

Feature `ORDER` with the entry point `OrderController#order()`:

- `OrderService#place()` is `DIRECT` (distance 1).
- `OrderController#<init>(OrderService)` (`INJECT_CONSTRUCTOR`) is `IMPLICIT_CLASS_FALLBACK` (distance 1, predecessor `OrderController#order()`).
- `OrderService#<init>(OrderRepository)` and `OrderService#getName()` are `IMPLICIT_CLASS_FALLBACK` (distance 2, predecessor `OrderService#place()`).
- `Report#getTitle()` is unreached, because no feature reaches `Report`.

Example 2: a getter with a caller, and a getter that calls itself.

```text
Controller#order() → OrderService#place()
Batch#run() → OrderService#getId()        (Batch is not reached)
OrderService#getNext() → OrderService#getNext()
entry point: Controller#order()
```

- `OrderService#getId()` has a caller, so it is not a candidate and does not go to this feature.
- `OrderService#getNext()` has no caller except itself, so it is a candidate and goes in as `IMPLICIT_CLASS_FALLBACK`. The call to itself inside the linked method is also counted, so `callCount` is 1.

Example 3: repeated linking.

```text
Controller#order() → OrderService#place()
OrderService#setRepository() (GETTER_SETTER, no caller) → Repository#save()
Repository#<init>() (INJECT_CONSTRUCTOR, no caller)
entry point: Controller#order()
```

- The first linking adds `OrderService#setRepository()`, and `Repository#save()` beyond it is `DIRECT`.
- The second linking adds `Repository#<init>()` as `IMPLICIT_CLASS_FALLBACK`. The path is `Controller#order()` → `OrderService#place()` → `OrderService#setRepository()` → `Repository#save()` → `Repository#<init>()`.

## 10.6 Example: shortest paths and static initialisation

```java
public class Entry {
    public void e() {
        B.b();
        A.a();
        X.m();
        new Holder().use();
    }
}
class A { static void a() { C.c(); } }
class B { static void b() { C.c(); } }
class C { static void c() {} }
class X {
    static final int VALUE = Y.n();
    static void m() {}
}
class Y { static int n() { return 1; } }
class Holder {
    private int value;
    void use() {}
    public int getValue() { return value; }
}
```

Feature `PATHS` (entry point `Entry#e()`) and feature `BOTH` (entry points `Entry#e()` and `C#c()`):

| Method | Feature | Kind | Shortest path |
|---|---|---|---|
| `C#c()` | `PATHS` | `DIRECT` | `Entry#e()` → `A#a()` → `C#c()` (the lexicographically smaller of `A#a()` and `B#b()`) |
| `Y#n()` | `PATHS` | `DIRECT` | `Entry#e()` → `X#m()` → `X#<clinit>()` → `Y#n()` (distance 3; `X#<clinit>()` is synthetic and is not recorded) |
| `Holder#getValue()` | `PATHS` | `IMPLICIT_CLASS_FALLBACK` | `Entry#e()` → `Holder#use()` → `Holder#getValue()` (the synthetic `Holder#<init>()` does not mark the type as reached) |
| `C#c()` | `BOTH` | `ENTRY_POINT` | `C#c()` (it is also called, but it is an entry point; `callCount` is 2) |

`callCount` of `Y#n()` is 1 (the call site from the reached `X#<clinit>()`). The edge `X#m()` → `X#<clinit>()` is not a call site, so it is not counted as a call to `X#<clinit>()`.

Static initialisation of the superclass: for `X extends P implements I` where `X`, `P` and `I` each have a `<clinit>()`, reaching a member of `X` follows `X#<clinit>()` → `P#<clinit>()`. `I#<clinit>()` is not followed, so methods called only from `I#<clinit>()` are unreached.
