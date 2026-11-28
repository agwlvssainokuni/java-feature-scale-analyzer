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
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Problem;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JavaParser（言語の水準は Java 25）による構造の解析（BR4.1〜BR4.6）。
 *
 * <p>u1 で記録するのは、最上位の型に直接宣言された、本体のある通常のメソッドとコンストラクタだけ。インターフェースのメソッド・record のコンパクトコンストラクタ・名前付きの入れ子の型のメソッドは u2 で扱い、u1 ではその行はメソッド外になる。
 */
final class JavaParserStructureAnalyzer implements StructureAnalyzer {

    private static final Logger LOG = LoggerFactory.getLogger(JavaParserStructureAnalyzer.class);

    private record Parsed(SourceFile file, CompilationUnit unit) {}

    private record Range(
            CallableDeclaration<?> declaration, MethodSignature signature, int start, int end, int column) {}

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

        // 1回目：構文解析と型の収集
        Map<String, TypeDeclaration<?>> typeDeclarations = new TreeMap<>();
        List<TypeUnit> types = new ArrayList<>();
        for (SourceFile file : sorted) {
            FileLineProfile profile = profileOf(profiles, file);
            String failure;
            if (profile.isUnreadable()) {
                // BR5.2：読めなかったファイルは totals 0 の UNPARSED にし、理由を写す
                failure = profile.readFailureReason();
            } else {
                try {
                    // LineClassifier が作った本文（BOM を除き、読めないバイトを置き換えたもの）を使い、ファイルを読み直さない
                    ParseResult<CompilationUnit> result = parser.parse(profile.decodedText());
                    if (result.isSuccessful() && result.getResult().isPresent()) {
                        CompilationUnit unit = result.getResult().get();
                        parsed.add(new Parsed(file, unit));
                        for (TypeDeclaration<?> type : unit.findAll(TypeDeclaration.class)) {
                            String fqcn = TypeNameResolver.fqcnOf(type);
                            if (typeDeclarations.putIfAbsent(fqcn, type) == null) {
                                types.add(new TypeUnit(fqcn, file.relativePath()));
                            }
                        }
                        continue;
                    }
                    failure = result.getProblems().stream()
                            .findFirst()
                            .map(Problem::getVerboseMessage)
                            .orElse("unknown parse problem");
                } catch (RuntimeException e) {
                    failure = "parser failed: " + e;
                }
            }
            // BR4.6：全行をメソッド外とし、解析不可として続ける
            String reason = failure.lines().findFirst().orElse(failure);
            measurements.add(new FileMeasurement(
                    file.relativePath(),
                    new SixBucketCounts(LineCounts.ZERO, profile.totals()),
                    LineCounts.ZERO,
                    ParseStatus.UNPARSED,
                    reason));
            diagnostics.add(Diagnostic.warning(DiagnosticKind.PARSE_FAILED, file.relativePath(), null, reason));
            LOG.debug("cannot parse {}: {}", file.relativePath(), reason);
        }

        TypeNameResolver resolver = new TypeNameResolver(typeDeclarations.keySet());
        IdentityHashMap<CallableDeclaration<?>, MethodSignature> signatures = new IdentityHashMap<>();
        Map<MethodSignature, MethodUnit> methods = new TreeMap<>();
        Map<String, CompilationUnit> units = new HashMap<>();

        // 2回目：メソッドの範囲と6区分
        for (Parsed p : parsed) {
            String path = p.file().relativePath();
            FileLineProfile profile = profileOf(profiles, p.file());
            units.put(path, p.unit());
            List<Range> ranges = new ArrayList<>();
            for (CallableDeclaration<?> declaration : recordedCallables(p.unit())) {
                MethodSignature signature = signatureOf(resolver, declaration);
                int start = declaration.getBegin().orElseThrow().line;
                int end = declaration.getEnd().orElseThrow().line;
                if (end > profile.lineClasses().size()) {
                    throw new FsaInternalException("method range exceeds the file length: " + signature);
                }
                ranges.add(new Range(
                        declaration,
                        signature,
                        start,
                        end,
                        declaration.getBegin().orElseThrow().column));
            }
            ranges.sort(Comparator.comparingInt(Range::start).thenComparingInt(Range::column));
            measureFile(path, profile, ranges, entrypoints, resolver, measurements, methods, signatures);
        }

        measurements.sort(Comparator.comparing(FileMeasurement::relativePath));
        types.sort(Comparator.comparing(TypeUnit::fqcn));
        LOG.debug(
                "structure: {} files, {} parsed, {} methods, {} types",
                sorted.size(),
                parsed.size(),
                methods.size(),
                types.size());
        return new StructureResult(
                measurements,
                List.copyOf(methods.values()),
                types,
                new ParsedSources(units, signatures, typeDeclarations, resolver),
                diagnostics);
    }

    private static FileLineProfile profileOf(Map<String, FileLineProfile> profiles, SourceFile file) {
        FileLineProfile profile = profiles.get(file.relativePath());
        if (profile == null) {
            throw new FsaInternalException("no line profile for " + file.relativePath());
        }
        return profile;
    }

    /** u1 で記録するメソッドとコンストラクタ（最上位のクラス・enum・record に直接宣言された、本体のあるもの）。 */
    private static List<CallableDeclaration<?>> recordedCallables(CompilationUnit unit) {
        List<CallableDeclaration<?>> result = new ArrayList<>();
        for (TypeDeclaration<?> type : unit.getTypes()) {
            if (type instanceof ClassOrInterfaceDeclaration c && c.isInterface()) {
                continue;
            }
            for (var member : type.getMembers()) {
                if (member instanceof MethodDeclaration method
                        && method.getBody().isPresent()) {
                    result.add(method);
                } else if (member instanceof ConstructorDeclaration constructor) {
                    result.add(constructor);
                }
            }
        }
        return result;
    }

    private static MethodSignature signatureOf(TypeNameResolver resolver, CallableDeclaration<?> declaration) {
        TypeDeclaration<?> owner =
                (TypeDeclaration<?>) declaration.getParentNode().orElseThrow();
        List<String> parameterTypes = new ArrayList<>();
        for (Parameter parameter : declaration.getParameters()) {
            String type = resolver.resolveType(parameter, parameter.getType());
            parameterTypes.add(parameter.isVarArgs() ? type + "[]" : type);
        }
        String name = declaration instanceof ConstructorDeclaration
                ? MethodSignature.CONSTRUCTOR_NAME
                : declaration.getNameAsString();
        return new MethodSignature(TypeNameResolver.fqcnOf(owner), name, parameterTypes);
    }

    private static void measureFile(
            String path,
            FileLineProfile profile,
            List<Range> ranges,
            Set<MethodSelector> entrypoints,
            TypeNameResolver resolver,
            List<FileMeasurement> measurements,
            Map<MethodSignature, MethodUnit> methods,
            IdentityHashMap<CallableDeclaration<?>, MethodSignature> signatures) {
        int lineCount = profile.lineClasses().size();
        // 行ごとの持ち主（ranges の添字、なければ -1）。1行に2つの範囲がかかるときは先に始まるメソッド（BR4.2）
        int[] owner = new int[lineCount + 2];
        java.util.Arrays.fill(owner, -1);
        for (int r = 0; r < ranges.size(); r++) {
            Range range = ranges.get(r);
            for (int line = range.start(); line <= range.end(); line++) {
                if (owner[line] < 0) {
                    owner[line] = r;
                }
            }
        }

        LineCounts[] inMethod = new LineCounts[ranges.size()];
        java.util.Arrays.fill(inMethod, LineCounts.ZERO);
        LineCounts outside = LineCounts.ZERO;
        LineCounts unattributed = LineCounts.ZERO;

        // BR4.3：範囲の外のコメント・空行は、後ろへ向かって最初の「範囲の行」か「範囲の外のコード行」の持ち主に属する
        int nextOwner = -2; // -2：見つからない（未帰属）、-1：メソッド外、0 以上：そのメソッド
        int[] attributedTo = new int[lineCount + 2];
        for (int line = lineCount; line >= 1; line--) {
            LineClass lineClass = profile.lineClass(line);
            if (owner[line] >= 0) {
                attributedTo[line] = owner[line];
                nextOwner = owner[line];
            } else if (lineClass == LineClass.CODE) {
                attributedTo[line] = -1;
                nextOwner = -1;
            } else {
                attributedTo[line] = nextOwner;
            }
        }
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

        LineCounts methodSum = LineCounts.ZERO;
        for (int r = 0; r < ranges.size(); r++) {
            Range range = ranges.get(r);
            methodSum = methodSum.plus(inMethod[r]);
            ImplicitRole role = entrypoints.stream().anyMatch(s -> s.matches(range.signature()))
                    ? ImplicitRole.ENTRY_POINT
                    : ImplicitRole.NORMAL;
            List<String> annotations = new ArrayList<>();
            for (AnnotationExpr annotation : range.declaration().getAnnotations()) {
                String written = annotation.getNameAsString();
                annotations.add(resolver.resolveName(annotation, written).orElse(written));
            }
            MethodUnit unit = new MethodUnit(
                    range.signature(),
                    range.signature().declaringType(),
                    path,
                    range.start(),
                    range.end(),
                    inMethod[r],
                    annotations,
                    role);
            if (methods.putIfAbsent(range.signature(), unit) != null) {
                throw new FsaInternalException("duplicate method signature: " + range.signature());
            }
            signatures.put(range.declaration(), range.signature());
        }

        // BR4.4：各メソッドの和 ＋ メソッド外 ＋ 未帰属 ＝ ファイル合計
        if (!methodSum.plus(outside).plus(unattributed).equals(profile.totals())) {
            throw new FsaInternalException("six-bucket counts do not add up to the file totals: " + path);
        }
        measurements.add(new FileMeasurement(
                path, new SixBucketCounts(methodSum, outside), unattributed, ParseStatus.PARSED, null));
    }
}
