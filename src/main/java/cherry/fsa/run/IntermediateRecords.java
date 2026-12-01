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
package cherry.fsa.run;

import static cherry.fsa.run.IntermediateRecordWriter.counts;
import static cherry.fsa.run.IntermediateRecordWriter.head;
import static cherry.fsa.run.IntermediateRecordWriter.signatures;
import static cherry.fsa.run.IntermediateRecordWriter.stringOrNull;
import static cherry.fsa.run.IntermediateRecordWriter.strings;

import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.Glob;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.Severity;
import cherry.fsa.definition.PlatformRule;
import cherry.fsa.run.IntermediateRecordReader.FieldType;
import cherry.fsa.run.IntermediateRecordReader.RecordException;
import cherry.fsa.run.IntermediateRecordReader.Simple;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonGenerator;

/**
 * 中間データ（E5）の各ファイルの1件の形。読むとき（report）と書くとき（analyze と、report の写し）で同じ形を使う。
 *
 * <p>各レコードは runId と rulesetVersion を持つ（BR7.2）。report の写しでは runId だけを新しい実行 ID に書き換え、rulesetVersion は元のまま書く（BR6.1）。
 */
final class IntermediateRecords {

    private IntermediateRecords() {}

    /**
     * すべてのレコードの先頭。
     *
     * @param runId 実行 ID
     * @param rulesetVersion ルールのバージョン
     */
    record Head(String runId, String rulesetVersion) {}

    /** features.jsonl の1件。 */
    record FeatureRecord(
            Head head, String featureId, @Nullable String description, List<String> entrypoints) {}

    /** platform-rules.jsonl の1件。 */
    record PlatformRuleRecord(Head head, PlatformRuleInput rule) {}

    /** files.jsonl の1件。 */
    record FileRecord(
            Head head,
            String relativePath,
            String module,
            ParseStatus parseStatus,
            @Nullable String parseFailureReason,
            LineCounts totals,
            LineCounts inMethod,
            LineCounts outsideMethod,
            LineCounts unattributed) {}

    /** types.jsonl の1件。 */
    record TypeRecord(
            Head head,
            String fqcn,
            String relativePath,
            List<String> annotations,
            List<String> supertypes,
            boolean isInterface,
            boolean isSpringComponent) {}

    /** methods.jsonl の1件。 */
    record MethodRecord(
            Head head,
            MethodSignature signature,
            String relativePath,
            int startLine,
            int endLine,
            ImplicitRole implicitRole,
            LineCounts inMethod,
            List<String> annotations) {}

    /** callsites.jsonl の1件。 */
    record CallSiteRecord(
            Head head,
            String callSiteId,
            MethodSignature caller,
            MethodSignature callee,
            String relativePath,
            int line,
            int column,
            int dispatchTargetCount) {}

    /** unresolved.jsonl の1件。 */
    record UnresolvedRecord(Head head, UnresolvedCall call) {}

    /** reach.jsonl の1件。 */
    record ReachRecord(
            Head head,
            String featureId,
            MethodSignature signature,
            ReachKind reachKind,
            int callCount,
            List<MethodSignature> shortestPath) {}

    /** diagnostics.jsonl の1件。 */
    record DiagnosticRecord(Head head, Diagnostic diagnostic) {}

    // ---- 項目と値の形（E5） ----

    private static Map<String, FieldType> fields(Object... pairs) {
        Map<String, FieldType> map = new LinkedHashMap<>();
        map.put("runId", Simple.STRING);
        map.put("rulesetVersion", Simple.STRING);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (FieldType) pairs[i + 1]);
        }
        return Map.copyOf(map);
    }

    static final Map<String, FieldType> FEATURE_FIELDS = fields(
            "featureId", Simple.STRING, "description", Simple.NULLABLE_STRING, "entrypoints", Simple.STRING_LIST);

    static final Map<String, FieldType> PLATFORM_RULE_FIELDS = fields(
            "ruleId", Simple.STRING, "granularity", Simple.STRING, "matchBy", Simple.STRING, "pattern", Simple.STRING);

    static final Map<String, FieldType> FILE_FIELDS = fields(
            "relativePath", Simple.STRING,
            "module", Simple.STRING,
            "parseStatus", Simple.STRING,
            "parseFailureReason", Simple.NULLABLE_STRING,
            "totals", Simple.LINE_COUNTS,
            "inMethod", Simple.LINE_COUNTS,
            "outsideMethod", Simple.LINE_COUNTS,
            "unattributed", Simple.LINE_COUNTS);

    static final Map<String, FieldType> TYPE_FIELDS = fields(
            "fqcn", Simple.STRING,
            "relativePath", Simple.STRING,
            "annotations", Simple.STRING_LIST,
            "supertypes", Simple.STRING_LIST,
            "isInterface", Simple.BOOLEAN,
            "isSpringComponent", Simple.BOOLEAN);

    static final Map<String, FieldType> METHOD_FIELDS = fields(
            "signature", Simple.STRING,
            "relativePath", Simple.STRING,
            "startLine", Simple.COUNT,
            "endLine", Simple.COUNT,
            "implicitRole", Simple.STRING,
            "inMethod", Simple.LINE_COUNTS,
            "annotations", Simple.STRING_LIST);

    static final Map<String, FieldType> CALL_SITE_FIELDS = fields(
            "callSiteId", Simple.STRING,
            "caller", Simple.STRING,
            "callee", Simple.STRING,
            "relativePath", Simple.STRING,
            "line", Simple.COUNT,
            "column", Simple.COUNT,
            "dispatchTargetCount", Simple.COUNT);

    static final Map<String, FieldType> UNRESOLVED_FIELDS = fields(
            "callSiteId", Simple.STRING,
            "caller", Simple.STRING,
            "expressionText", Simple.STRING,
            "reason", Simple.STRING,
            "relativePath", Simple.STRING,
            "line", Simple.COUNT);

    static final Map<String, FieldType> REACH_FIELDS = fields(
            "featureId", Simple.STRING,
            "signature", Simple.STRING,
            "reachKind", Simple.STRING,
            "callCount", Simple.COUNT,
            "shortestPath", Simple.STRING_LIST);

    static final Map<String, FieldType> DIAGNOSTIC_FIELDS = fields(
            "severity", Simple.STRING,
            "kind", Simple.STRING,
            "relativePath", Simple.NULLABLE_STRING,
            "line", Simple.NULLABLE_COUNT,
            "message", Simple.STRING);

    // ---- 読んだ値からレコードを作る ----

    static FeatureRecord feature(Map<String, Object> v) {
        return new FeatureRecord(
                headOf(v), required(v, "featureId"), (String) v.get("description"), stringList(v, "entrypoints"));
    }

    static PlatformRuleRecord platformRule(Map<String, Object> v) {
        String ruleId = required(v, "ruleId");
        Granularity granularity = enumValue(Granularity.class, v, "granularity");
        MatchBy matchBy = enumValue(MatchBy.class, v, "matchBy");
        String pattern = required(v, "pattern");
        if (!PlatformRule.isAllowed(granularity, matchBy)) {
            throw new RecordException("matchBy", "粒度 " + granularity + " と当て方 " + matchBy + " の組は使えません。");
        }
        try {
            if (granularity == Granularity.FILE) {
                Glob.compile(pattern);
            } else if (matchBy == MatchBy.SIGNATURE) {
                MethodSelector.parse(pattern);
            }
        } catch (IllegalArgumentException e) {
            throw new RecordException("pattern", "pattern「" + pattern + "」の形が正しくありません（" + e.getMessage() + "）。");
        }
        return new PlatformRuleRecord(headOf(v), new PlatformRuleInput(ruleId, granularity, pattern, matchBy));
    }

    static FileRecord file(Map<String, Object> v) {
        ParseStatus status = enumValue(ParseStatus.class, v, "parseStatus");
        String reason = (String) v.get("parseFailureReason");
        LineCounts totals = lineCounts(v, "totals");
        LineCounts inMethod = lineCounts(v, "inMethod");
        LineCounts outside = lineCounts(v, "outsideMethod");
        LineCounts unattributed = lineCounts(v, "unattributed");
        if (!inMethod.plus(outside).plus(unattributed).equals(totals)) {
            throw new RecordException("totals", "totals が inMethod・outsideMethod・unattributed の和と違います。");
        }
        return new FileRecord(
                headOf(v),
                required(v, "relativePath"),
                required(v, "module"),
                status,
                reason,
                totals,
                inMethod,
                outside,
                unattributed);
    }

    static TypeRecord type(Map<String, Object> v) {
        return new TypeRecord(
                headOf(v),
                required(v, "fqcn"),
                required(v, "relativePath"),
                stringList(v, "annotations"),
                stringList(v, "supertypes"),
                bool(v, "isInterface"),
                bool(v, "isSpringComponent"));
    }

    static MethodRecord method(Map<String, Object> v) {
        int startLine = count(v, "startLine");
        int endLine = count(v, "endLine");
        if (startLine < 1 || endLine < startLine) {
            throw new RecordException("startLine", "startLine と endLine の範囲が正しくありません。");
        }
        return new MethodRecord(
                headOf(v),
                signature(v, "signature"),
                required(v, "relativePath"),
                startLine,
                endLine,
                enumValue(ImplicitRole.class, v, "implicitRole"),
                lineCounts(v, "inMethod"),
                stringList(v, "annotations"));
    }

    static CallSiteRecord callSite(Map<String, Object> v) {
        int line = count(v, "line");
        int column = count(v, "column");
        int targets = count(v, "dispatchTargetCount");
        if (line < 1 || column < 1 || targets < 1) {
            throw new RecordException("line", "line・column・dispatchTargetCount は 1 以上です。");
        }
        return new CallSiteRecord(
                headOf(v),
                required(v, "callSiteId"),
                signature(v, "caller"),
                signature(v, "callee"),
                required(v, "relativePath"),
                line,
                column,
                targets);
    }

    static UnresolvedRecord unresolved(Map<String, Object> v) {
        int line = count(v, "line");
        if (line < 1) {
            throw new RecordException("line", "line は 1 以上です。");
        }
        return new UnresolvedRecord(
                headOf(v),
                new UnresolvedCall(
                        required(v, "callSiteId"),
                        signature(v, "caller"),
                        required(v, "expressionText"),
                        enumValue(UnresolvedCall.Reason.class, v, "reason"),
                        required(v, "relativePath"),
                        line));
    }

    static ReachRecord reach(Map<String, Object> v) {
        MethodSignature signature = signature(v, "signature");
        List<MethodSignature> path = new ArrayList<>();
        for (String text : stringList(v, "shortestPath")) {
            path.add(parseSignature("shortestPath", text));
        }
        if (path.isEmpty() || !path.getLast().equals(signature)) {
            throw new RecordException("shortestPath", "shortestPath が signature で終わっていません。");
        }
        return new ReachRecord(
                headOf(v),
                required(v, "featureId"),
                signature,
                enumValue(ReachKind.class, v, "reachKind"),
                count(v, "callCount"),
                List.copyOf(path));
    }

    static DiagnosticRecord diagnostic(Map<String, Object> v) {
        Object line = v.get("line");
        try {
            return new DiagnosticRecord(
                    headOf(v),
                    new Diagnostic(
                            enumValue(Severity.class, v, "severity"),
                            enumValue(DiagnosticKind.class, v, "kind"),
                            (String) v.get("relativePath"),
                            line == null ? null : ((Long) line).intValue(),
                            required(v, "message")));
        } catch (IllegalArgumentException e) {
            throw new RecordException("line", "line は 1 以上です。");
        }
    }

    // ---- レコードを書く（キーは E5 の列の順） ----

    static void write(JsonGenerator g, String runId, FeatureRecord r) {
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("featureId", r.featureId());
        stringOrNull(g, "description", r.description());
        strings(g, "entrypoints", r.entrypoints());
    }

    static void write(JsonGenerator g, String runId, String rulesetVersion, PlatformRuleInput rule) {
        head(g, runId, rulesetVersion);
        g.writeStringProperty("ruleId", rule.ruleId());
        g.writeStringProperty("granularity", rule.granularity().name());
        g.writeStringProperty("matchBy", rule.matchBy().name());
        g.writeStringProperty("pattern", rule.pattern());
    }

    static void write(JsonGenerator g, String runId, FileRecord r) {
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("relativePath", r.relativePath());
        g.writeStringProperty("module", r.module());
        g.writeStringProperty("parseStatus", r.parseStatus().name());
        stringOrNull(g, "parseFailureReason", r.parseFailureReason());
        counts(g, "totals", r.totals());
        counts(g, "inMethod", r.inMethod());
        counts(g, "outsideMethod", r.outsideMethod());
        counts(g, "unattributed", r.unattributed());
    }

    static void write(JsonGenerator g, String runId, TypeRecord r) {
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("fqcn", r.fqcn());
        g.writeStringProperty("relativePath", r.relativePath());
        strings(g, "annotations", r.annotations());
        strings(g, "supertypes", r.supertypes());
        g.writeBooleanProperty("isInterface", r.isInterface());
        g.writeBooleanProperty("isSpringComponent", r.isSpringComponent());
    }

    static void write(JsonGenerator g, String runId, MethodRecord r) {
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("signature", r.signature().text());
        g.writeStringProperty("relativePath", r.relativePath());
        g.writeNumberProperty("startLine", r.startLine());
        g.writeNumberProperty("endLine", r.endLine());
        g.writeStringProperty("implicitRole", r.implicitRole().name());
        counts(g, "inMethod", r.inMethod());
        strings(g, "annotations", r.annotations());
    }

    static void write(JsonGenerator g, String runId, CallSiteRecord r) {
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("callSiteId", r.callSiteId());
        g.writeStringProperty("caller", r.caller().text());
        g.writeStringProperty("callee", r.callee().text());
        g.writeStringProperty("relativePath", r.relativePath());
        g.writeNumberProperty("line", r.line());
        g.writeNumberProperty("column", r.column());
        g.writeNumberProperty("dispatchTargetCount", r.dispatchTargetCount());
    }

    static void write(JsonGenerator g, String runId, UnresolvedRecord r) {
        UnresolvedCall call = r.call();
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("callSiteId", call.callSiteId());
        g.writeStringProperty("caller", call.caller().text());
        g.writeStringProperty("expressionText", call.expressionText());
        g.writeStringProperty("reason", call.reason().name());
        g.writeStringProperty("relativePath", call.relativePath());
        g.writeNumberProperty("line", call.line());
    }

    static void write(JsonGenerator g, String runId, ReachRecord r) {
        head(g, runId, r.head().rulesetVersion());
        g.writeStringProperty("featureId", r.featureId());
        g.writeStringProperty("signature", r.signature().text());
        g.writeStringProperty("reachKind", r.reachKind().name());
        g.writeNumberProperty("callCount", r.callCount());
        signatures(g, "shortestPath", r.shortestPath());
    }

    // ---- 値の取り出し ----

    private static Head headOf(Map<String, Object> v) {
        return new Head(required(v, "runId"), required(v, "rulesetVersion"));
    }

    static String required(Map<String, Object> v, String name) {
        Object value = v.get(name);
        if (value == null) {
            throw new RecordException(name, name + " がありません。");
        }
        return (String) value;
    }

    @SuppressWarnings("unchecked") // IntermediateRecordReader は STRING_LIST を List<String> で作る
    private static List<String> stringList(Map<String, Object> v, String name) {
        Object value = v.get(name);
        if (value == null) {
            throw new RecordException(name, name + " がありません。");
        }
        return (List<String>) value;
    }

    private static int count(Map<String, Object> v, String name) {
        Object value = v.get(name);
        if (value == null) {
            throw new RecordException(name, name + " がありません。");
        }
        return ((Long) value).intValue();
    }

    private static boolean bool(Map<String, Object> v, String name) {
        Object value = v.get(name);
        if (value == null) {
            throw new RecordException(name, name + " がありません。");
        }
        return (Boolean) value;
    }

    private static LineCounts lineCounts(Map<String, Object> v, String name) {
        Object value = v.get(name);
        if (value == null) {
            throw new RecordException(name, name + " がありません。");
        }
        return (LineCounts) value;
    }

    static <E extends Enum<E>> E enumValue(Class<E> type, Map<String, Object> v, String name) {
        String text = required(v, name);
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(text)) {
                return constant;
            }
        }
        throw new RecordException(name, name + " の値「" + text + "」は知らない値です。");
    }

    private static MethodSignature signature(Map<String, Object> v, String name) {
        return parseSignature(name, required(v, name));
    }

    /** {@code declaringType#name(types)} の形のシグネチャを読む（引数の並びは必須）。 */
    static MethodSignature parseSignature(String item, String text) {
        try {
            MethodSelector selector = MethodSelector.parse(text);
            if (selector.isAllOverloads()) {
                throw new IllegalArgumentException("parameter list is missing");
            }
            // 引数を省いた指定は上で誤りにしたので、引数の並びは必ずある
            return new MethodSignature(
                    selector.declaringType(), selector.name(), Objects.requireNonNull(selector.parameterTypes()));
        } catch (IllegalArgumentException e) {
            throw new RecordException(item, item + " のシグネチャ「" + text + "」の形が正しくありません。");
        }
    }
}
