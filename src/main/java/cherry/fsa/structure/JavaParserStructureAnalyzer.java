/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.fsa.structure;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.SixBucketCounts;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.MethodCollector.Declared;
import cherry.fsa.structure.TypeCollector.Collected;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Problem;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JavaParser（言語の水準は Java 25）による構造の解析（BR2〜BR6）。
 *
 * <p>1つのファイルの構文解析と構文木の走査は、スタック 64 MB の専用のスレッド（{@link ParserThread}）の上で行う。構文解析の前に括弧の入れ子の深さを数え、{@link #MAX_NESTING_DEPTH} を超えるファイルは構文解析せずに解析不可にする。上限の内でも {@link StackOverflowError} が起きれば、そのファイルを解析不可にする。そのほかの {@link Error} と不変条件の破れは捕まえない（内部エラー、終了コード 3。NFR9.5）。
 */
final class JavaParserStructureAnalyzer implements StructureAnalyzer {

    /** 括弧（丸括弧・波括弧・角括弧）の入れ子の深さの上限。超えるファイルは解析不可にする。 */
    static final int MAX_NESTING_DEPTH = 1000;

    private static final Logger LOG = LoggerFactory.getLogger(JavaParserStructureAnalyzer.class);

    private record Parsed(SourceFile file, FileLineProfile profile, CompilationUnit unit) {}

    /** 1つのファイルの構文解析の結果。unit が null なら failure が理由。 */
    private record ParseOutcome(
            @Nullable CompilationUnit unit, @Nullable String failure) {}

    /** 計測したメソッド（シグネチャの一意化と暗黙の役割の前）。 */
    private record Measured(Declared declared, String relativePath, LineCounts inMethod, List<String> annotations) {}

    /** 集めた型と、宣言したファイル。 */
    private record FileType(Collected collected, String relativePath) {}

    /** 1つのファイルの計測の結果（全部そろってから全体に加える）。 */
    private record FileResult(FileMeasurement measurement, List<Measured> methods, List<FileType> types) {}

    /** Spring の標準の印（BR6.3）。 */
    static final Set<String> STANDARD_SPRING_MARKS = Set.of(
            "org.springframework.stereotype.Component",
            "org.springframework.stereotype.Service",
            "org.springframework.stereotype.Repository",
            "org.springframework.stereotype.Controller",
            "org.springframework.web.bind.annotation.RestController",
            "org.springframework.web.bind.annotation.ControllerAdvice",
            "org.springframework.web.bind.annotation.RestControllerAdvice",
            "org.springframework.context.annotation.Configuration",
            "org.springframework.boot.autoconfigure.SpringBootApplication");

    @Override
    public StructureResult analyze(
            List<SourceFile> files, Map<String, FileLineProfile> profiles, Set<MethodSelector> entrypoints) {
        JavaParser parser =
                new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_25));
        List<SourceFile> sorted = new ArrayList<>(files);
        sorted.sort(Comparator.comparing(SourceFile::relativePath));

        List<Diagnostic> diagnostics = new ArrayList<>();
        List<FileMeasurement> measurements = new ArrayList<>();
        List<Parsed> parsed = new ArrayList<>();

        // 第1段：全ファイルを構文解析し、型の名前の一覧を作る（WF2 の 1）
        Map<String, TypeDeclaration<?>> typeDeclarations = new TreeMap<>();
        for (SourceFile file : sorted) {
            FileLineProfile profile = profileOf(profiles, file);
            ParseOutcome outcome = parse(parser, profile);
            if (outcome.unit() == null) {
                // 構文木を作れなかったときは parse() が必ず理由を入れる
                unparsed(file, profile, Objects.requireNonNull(outcome.failure()), measurements, diagnostics);
                continue;
            }
            parsed.add(new Parsed(file, profile, outcome.unit()));
            for (TypeDeclaration<?> type : outcome.unit().findAll(TypeDeclaration.class)) {
                typeDeclarations.putIfAbsent(TypeNameResolver.fqcnOf(type), type);
            }
        }

        TypeNameResolver resolver = new TypeNameResolver(typeDeclarations.keySet());
        Map<String, CompilationUnit> units = new HashMap<>();
        List<Measured> measured = new ArrayList<>();
        List<FileType> collectedTypes = new ArrayList<>();

        // 第2段：ファイルごとの型の情報・メソッドの範囲・6区分（WF2 の 3）
        for (Parsed p : parsed) {
            String path = p.file().relativePath();
            FileResult result;
            try {
                result = ParserThread.call(() -> measureFile(path, p.profile(), p.unit(), resolver));
            } catch (StackOverflowError e) {
                unparsed(
                        p.file(),
                        p.profile(),
                        "nesting too deep: stack overflow while walking the syntax tree",
                        measurements,
                        diagnostics);
                continue;
            }
            measured.addAll(result.methods());
            collectedTypes.addAll(result.types());
            units.put(path, p.unit());
            measurements.add(result.measurement());
        }

        // 全ファイルの後：Spring の印（WF2 の 2）、型の FQCN の一意化と型の情報（BR6.3〜BR6.5）
        Set<String> marks = springMarks(collectedTypes);
        collectedTypes.sort(Comparator.comparing(FileType::relativePath)
                .thenComparingInt(t -> t.collected().startLine()));
        IdentityHashMap<Node, String> typeNames = new IdentityHashMap<>();
        IdentityHashMap<Node, Boolean> springOwners = new IdentityHashMap<>();
        Set<String> seenTypes = new HashSet<>();
        List<TypeUnit> types = new ArrayList<>();
        for (FileType fileType : collectedTypes) {
            Collected c = fileType.collected();
            String name = c.fqcn();
            if (!seenTypes.add(name)) {
                String distinct = name + "@" + location(fileType.relativePath(), c.startLine());
                diagnostics.add(Diagnostic.warning(
                        DiagnosticKind.DUPLICATE_SIGNATURE,
                        fileType.relativePath(),
                        c.startLine(),
                        "duplicate type " + DisplayText.quote(name) + "; distinguished as "
                                + DisplayText.quote(String.valueOf(distinct))));
                name = distinct;
                seenTypes.add(name);
                if (c.node() instanceof TypeDeclaration<?> declaration) {
                    typeDeclarations.put(name, declaration);
                }
            }
            typeNames.put(c.node(), name);
            String enclosing = c.enclosing() == null ? null : typeNames.get(c.enclosing());
            boolean springComponent = c.annotations().stream().anyMatch(marks::contains);
            springOwners.put(c.node(), springComponent);
            types.add(new TypeUnit(
                    name,
                    fileType.relativePath(),
                    c.kind(),
                    c.annotations(),
                    c.supertypes(),
                    c.kind() == TypeUnit.Kind.INTERFACE || c.kind() == TypeUnit.Kind.ANNOTATION,
                    springComponent,
                    enclosing));
        }

        // シグネチャの一意化（BR6.5）と暗黙の役割（BR4）
        measured.sort(Comparator.comparing(Measured::relativePath)
                .thenComparingInt(m -> m.declared().startLine())
                .thenComparingInt(m -> m.declared().startColumn()));
        IdentityHashMap<BodyDeclaration<?>, MethodSignature> signatures = new IdentityHashMap<>();
        Map<MethodSignature, MethodUnit> methods = new TreeMap<>();
        for (Measured m : measured) {
            Declared declared = m.declared();
            String declaringType = typeNames.get(declared.owner());
            if (declaringType == null) {
                throw new FsaInternalException("no type recorded for method " + declared.signature());
            }
            // 型の FQCN を区別したら、そのメソッドも区別したもの（正規形でない）になる
            boolean distinguished = !declaringType.equals(declared.declaringType());
            MethodSignature signature = new MethodSignature(
                    declaringType,
                    declared.signature().name(),
                    declared.signature().parameterTypes());
            if (methods.containsKey(signature)) {
                String distinct = declaringType + "@" + location(m.relativePath(), declared.startLine());
                diagnostics.add(Diagnostic.warning(
                        DiagnosticKind.DUPLICATE_SIGNATURE,
                        m.relativePath(),
                        declared.startLine(),
                        "duplicate method signature " + DisplayText.quote(signature.text()) + "; distinguished with "
                                + DisplayText.quote(String.valueOf(distinct))));
                signature = new MethodSignature(distinct, signature.name(), signature.parameterTypes());
                distinguished = true;
            }
            MethodSignature finalSignature = signature;
            // 区別したメソッドは、エントリポイントの指定には当てはまらない（BR6.5）
            boolean entry = !distinguished && entrypoints.stream().anyMatch(s -> s.matches(finalSignature));
            ImplicitRole role = ImplicitRoles.of(
                    declared,
                    m.annotations(),
                    entry,
                    springOwners.getOrDefault(declared.owner(), Boolean.FALSE),
                    resolver);
            MethodUnit unit = new MethodUnit(
                    signature,
                    signature.declaringType(),
                    m.relativePath(),
                    declared.startLine(),
                    declared.endLine(),
                    m.inMethod(),
                    m.annotations(),
                    role,
                    declared.kind(),
                    declared.hasBody(),
                    declared.isStatic());
            if (methods.putIfAbsent(signature, unit) != null) {
                throw new FsaInternalException("duplicate method signature after distinguishing: " + signature);
            }
            signatures.put(declared.declaration(), signature);
        }

        measurements.sort(Comparator.comparing(FileMeasurement::relativePath));
        types.sort(Comparator.comparing(TypeUnit::fqcn));
        LOG.debug(
                "structure: {} files, {} parsed, {} methods, {} types",
                sorted.size(),
                units.size(),
                methods.size(),
                types.size());
        return new StructureResult(
                measurements,
                List.copyOf(methods.values()),
                types,
                new ParsedSources(units, signatures, typeDeclarations, resolver),
                diagnostics);
    }

    /**
     * BR6.3：Spring の印。標準の印から始め、印が付いたソースの中のアノテーション型を、増えなくなるまで加える。
     *
     * @return 印の FQCN
     */
    private static Set<String> springMarks(List<FileType> types) {
        Set<String> marks = new HashSet<>(STANDARD_SPRING_MARKS);
        boolean added = true;
        while (added) {
            added = false;
            for (FileType type : types) {
                Collected c = type.collected();
                if (c.kind() == TypeUnit.Kind.ANNOTATION
                        && !marks.contains(c.fqcn())
                        && c.annotations().stream().anyMatch(marks::contains)) {
                    marks.add(c.fqcn());
                    added = true;
                }
            }
        }
        return marks;
    }

    /** 区別のための場所（{@code <relativePath>:<startLine>}）。シグネチャは空白を持てないので、パスの空白は {@code %XX} にする。 */
    private static String location(String relativePath, int line) {
        StringBuilder text = new StringBuilder();
        relativePath.codePoints().forEach(c -> {
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                text.append(String.format(Locale.ROOT, "%%%02X", c));
            } else {
                text.appendCodePoint(c);
            }
        });
        return text.append(':').append(line).toString();
    }

    /** 構文解析する。読めなかったファイル・入れ子が深すぎるファイル・構文の誤りは理由を返す。 */
    private static ParseOutcome parse(JavaParser parser, FileLineProfile profile) {
        if (profile.isUnreadable()) {
            // BR5.2：読めなかったファイルは totals 0 の UNPARSED にし、理由を写す
            return new ParseOutcome(null, profile.readFailureReason());
        }
        String text = profile.decodedText();
        int depth = NestingDepth.maxDepth(text);
        if (depth > MAX_NESTING_DEPTH) {
            return new ParseOutcome(
                    null, "nesting too deep: " + depth + " levels of brackets (limit " + MAX_NESTING_DEPTH + ")");
        }
        try {
            // LineClassifier が作った本文（BOM を除き、読めないバイトを置き換えたもの）を使い、ファイルを読み直さない
            return ParserThread.call(() -> {
                try {
                    ParseResult<CompilationUnit> result = parser.parse(text);
                    if (result.isSuccessful() && result.getResult().isPresent()) {
                        return new ParseOutcome(result.getResult().get(), null);
                    }
                    String failure = result.getProblems().stream()
                            .findFirst()
                            .map(Problem::getVerboseMessage)
                            .orElse("unknown parse problem");
                    return new ParseOutcome(null, failure);
                } catch (RuntimeException e) {
                    return new ParseOutcome(null, "parser failed: " + e);
                }
            });
        } catch (StackOverflowError e) {
            return new ParseOutcome(null, "nesting too deep: stack overflow while parsing");
        }
    }

    /** BR5.1：全行をメソッド外とし、解析不可として理由を記録して続ける。 */
    private static void unparsed(
            SourceFile file,
            FileLineProfile profile,
            String failure,
            List<FileMeasurement> measurements,
            List<Diagnostic> diagnostics) {
        String reason = failure.lines().findFirst().orElse(failure);
        measurements.add(new FileMeasurement(
                file.relativePath(),
                new SixBucketCounts(LineCounts.ZERO, profile.totals()),
                LineCounts.ZERO,
                ParseStatus.UNPARSED,
                reason));
        // 構文解析の誤りの文はソースの断片を含みうるので、診断の文に入れる前に加工する（NFR10.7）
        diagnostics.add(
                Diagnostic.warning(DiagnosticKind.PARSE_FAILED, file.relativePath(), null, DisplayText.quote(reason)));
        LOG.debug("cannot parse {}: {}", file.relativePath(), reason);
    }

    private static FileLineProfile profileOf(Map<String, FileLineProfile> profiles, SourceFile file) {
        FileLineProfile profile = profiles.get(file.relativePath());
        if (profile == null) {
            throw new FsaInternalException("no line profile for " + file.relativePath());
        }
        return profile;
    }

    /** 1つのファイルのメソッドの範囲・行の持ち主・帰属・6区分を決める（BR2・BR3）。専用のスレッドの上で動く。 */
    private static FileResult measureFile(
            String path, FileLineProfile profile, CompilationUnit compilationUnit, TypeNameResolver resolver) {
        int lineCount = profile.lineClasses().size();
        List<Declared> ranges = new ArrayList<>(MethodCollector.collect(compilationUnit, resolver));
        for (Declared declared : ranges) {
            if (declared.endLine() > lineCount || declared.startLine() > declared.endLine()) {
                throw new FsaInternalException("method range is outside the file: " + declared.signature() + " ("
                        + declared.startLine() + "-" + declared.endLine() + " of " + lineCount + ")");
            }
        }
        // BR2.3：開始行（同じなら開始の列）の順。行の持ち主は、その行を範囲に含むメソッドのうち最も前に始まるもの
        ranges.sort(Comparator.comparingInt(Declared::startLine).thenComparingInt(Declared::startColumn));
        int[] owner = new int[lineCount + 2];
        Arrays.fill(owner, -1);
        for (int r = 0; r < ranges.size(); r++) {
            Declared range = ranges.get(r);
            for (int line = range.startLine(); line <= range.endLine(); line++) {
                if (owner[line] < 0) {
                    owner[line] = r;
                }
            }
        }

        // BR3：持ち主の行はそのメソッド。範囲の外のコメント・空行は、後ろへ向かって最初の「持ち主の行」か「範囲の外のコード行」に属し、
        // どちらもなければ未帰属。持ち主の行がないメソッドには、何も帰属しない
        int nextOwner = -2; // -2：見つからない（未帰属）、-1：メソッド外、0 以上：そのメソッド
        int[] attributedTo = new int[lineCount + 2];
        for (int line = lineCount; line >= 1; line--) {
            if (owner[line] >= 0) {
                attributedTo[line] = owner[line];
                nextOwner = owner[line];
            } else if (profile.lineClass(line) == LineClass.CODE) {
                attributedTo[line] = -1;
                nextOwner = -1;
            } else {
                attributedTo[line] = nextOwner;
            }
        }
        LineCounts[] inMethod = new LineCounts[ranges.size()];
        Arrays.fill(inMethod, LineCounts.ZERO);
        LineCounts outside = LineCounts.ZERO;
        LineCounts unattributed = LineCounts.ZERO;
        for (int line = 1; line <= lineCount; line++) {
            LineCounts one = LineCounts.of(profile.lineClass(line));
            int target = attributedTo[line];
            if (target >= 0) {
                inMethod[target] = inMethod[target].plus(one);
            } else if (target == -1) {
                outside = outside.plus(one);
            } else {
                unattributed = unattributed.plus(one);
            }
        }

        List<Measured> methods = new ArrayList<>();
        LineCounts methodSum = LineCounts.ZERO;
        for (int r = 0; r < ranges.size(); r++) {
            Declared declared = ranges.get(r);
            methodSum = methodSum.plus(inMethod[r]);
            List<String> annotations = new ArrayList<>();
            for (AnnotationExpr annotation : declared.declaration().getAnnotations()) {
                String written = annotation.getNameAsString();
                annotations.add(resolver.resolveName(annotation, written).orElse(written));
            }
            methods.add(new Measured(declared, path, inMethod[r], annotations));
        }

        // BR2.5：各メソッドの和 ＋ メソッド外 ＋ 未帰属 ＝ ファイル合計
        if (!methodSum.plus(outside).plus(unattributed).equals(profile.totals())) {
            throw new FsaInternalException("six-bucket counts do not add up to the file totals: " + path);
        }
        FileMeasurement measurement = new FileMeasurement(
                path, new SixBucketCounts(methodSum, outside), unattributed, ParseStatus.PARSED, null);
        List<FileType> types = new ArrayList<>();
        for (Collected collected : TypeCollector.collect(compilationUnit, resolver)) {
            types.add(new FileType(collected, path));
        }
        return new FileResult(measurement, methods, types);
    }
}
