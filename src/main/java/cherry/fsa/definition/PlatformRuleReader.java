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
package cherry.fsa.definition;

import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.Glob;
import cherry.fsa.definition.DocumentNode.ArrayNode;
import cherry.fsa.definition.DocumentNode.Field;
import cherry.fsa.definition.DocumentNode.ObjectNode;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 基盤コード定義を E3 の項目に照らして確かめ、規則にする（BR4.1〜BR4.5、BR6.1）。YAML / JSON は木から、CSV は行と列から読む。
 *
 * <p>同じ内容を3形式のどれで書いても、同じ並びの規則（sourceFile と sourceLine を除く）になる。省いた id は規則の並びの番号から {@code rule-<番号>}（1 から）を振る。
 */
final class PlatformRuleReader {

    private static final List<String> ROOT_KEYS = List.of("schemaVersion", "rules");
    private static final List<String> RULE_KEYS = List.of("id", "file", "class", "method");
    private static final List<String> TARGET_KEYS = List.of("file", "class", "method");
    private static final List<String> CLASS_KEYS = List.of("package", "fqcn", "suffix", "annotation");
    private static final List<String> CSV_HEADER = List.of("id", "granularity", "matchBy", "pattern");

    private static final String RULES_FORM = "rules に規則の並びを書いてください（0 件でもよい）。1つの規則には file・class・method のどれか1つを書きます"
            + "（例：- file: \"**/common/**/*.java\"、- class: { package: cherry.app.common }、- method: cherry.app.Svc#audit）。";
    private static final String CLASS_FORM =
            "class には package・fqcn・suffix・annotation のどれか1つだけを書いてください（例：class: { suffix: Util }）。";

    private final TreeChecks checks;
    private final Path file;
    private final Set<String> ids = new HashSet<>();
    private final List<PlatformRule> rules = new ArrayList<>();
    private int ruleCount;

    PlatformRuleReader(TreeChecks checks, Path file) {
        this.checks = checks;
        this.file = file;
    }

    /**
     * YAML / JSON の木を読む。
     *
     * @param root ルートの節（空の文書なら null）
     * @return 規則（書かれた順。誤りのある規則は含まない）
     */
    List<PlatformRule> readTree(@Nullable DocumentNode root) {
        if (root == null) {
            checks.problem(null, "rules", "基盤コード定義が空です。", RULES_FORM);
            return List.of();
        }
        ObjectNode object = checks.object(root, "(ルート)", RULES_FORM);
        if (object == null) {
            return List.of();
        }
        checks.unknownKeys(object, "", ROOT_KEYS);
        checks.schemaVersion(object);
        Optional<Field> rulesField = object.field("rules");
        if (rulesField.isEmpty()) {
            checks.problem(object.line(), "rules", "rules がありません。", RULES_FORM);
            return List.of();
        }
        ArrayNode list = checks.array(rulesField.get().value(), "rules", RULES_FORM);
        if (list == null) {
            return List.of();
        }
        for (int i = 0; i < list.items().size(); i++) {
            readTreeRule(list.items().get(i), "rules[" + i + "]");
        }
        return List.copyOf(rules);
    }

    private void readTreeRule(DocumentNode node, String item) {
        int number = ++ruleCount;
        ObjectNode rule = checks.object(node, item, RULES_FORM);
        if (rule == null) {
            return;
        }
        checks.unknownKeys(rule, item, RULE_KEYS);
        List<Field> targets = rule.fields().stream()
                .filter(f -> TARGET_KEYS.contains(f.name()))
                .toList();
        if (targets.size() != 1) {
            checks.problem(
                    rule.line(),
                    item,
                    targets.isEmpty()
                            ? "規則に file・class・method のどれもありません。"
                            : "1つの規則に file・class・method のうち2つ以上が書かれています。",
                    "1つの規則には file・class・method のどれか1つだけを書いてください。2つ当てたいときは規則を分けます。");
            readId(rule, item, number);
            return;
        }
        String id = readId(rule, item, number);
        Field target = targets.getFirst();
        String targetItem = TreeChecks.path(item, target.name());
        switch (target.name()) {
            case "file" -> {
                String pattern =
                        checks.string(target, targetItem, "file には glob を文字列で書いてください（例：\"**/common/**/*.java\"）。");
                add(id, Granularity.FILE, MatchBy.GLOB, pattern, target.line(), targetItem, rule.line());
            }
            case "method" -> {
                String pattern = checks.string(target, targetItem, "method にはメソッドの指定を文字列で書いてください。");
                add(id, Granularity.METHOD, MatchBy.SIGNATURE, pattern, target.line(), targetItem, rule.line());
            }
            default -> readClassRule(id, target, targetItem, rule.line());
        }
    }

    private void readClassRule(@Nullable String id, Field target, String targetItem, int ruleLine) {
        ObjectNode object = checks.object(target.value(), targetItem, CLASS_FORM);
        if (object == null) {
            return;
        }
        checks.unknownKeys(object, targetItem, CLASS_KEYS);
        List<Field> keys = object.fields().stream()
                .filter(f -> CLASS_KEYS.contains(f.name()))
                .toList();
        if (keys.size() != 1) {
            checks.problem(
                    target.line(),
                    targetItem,
                    keys.isEmpty() ? "class に package・fqcn・suffix・annotation のどれもありません。" : "class に2つ以上のキーが書かれています。",
                    CLASS_FORM);
            return;
        }
        Field key = keys.getFirst();
        String keyItem = TreeChecks.path(targetItem, key.name());
        String pattern = checks.string(key, keyItem, CLASS_FORM);
        MatchBy matchBy = MatchBy.valueOf(key.name().toUpperCase(Locale.ROOT));
        add(id, Granularity.CLASS, matchBy, pattern, key.line(), keyItem, ruleLine);
    }

    private @Nullable String readId(ObjectNode rule, String item, int number) {
        Optional<Field> field = rule.field("id");
        if (field.isEmpty() || TreeChecks.isNull(field.get())) {
            return claimId("rule-" + number, rule.line(), TreeChecks.path(item, "id"));
        }
        String idItem = TreeChecks.path(item, "id");
        String id = checks.string(field.get(), idItem, idFix());
        return id == null ? null : checkId(id, field.get().line(), idItem);
    }

    /**
     * CSV の行と列を読む。
     *
     * @param rows 行（見出しを含む）
     * @return 規則（書かれた順。誤りのある規則は含まない）
     */
    List<PlatformRule> readCsv(List<SafeDocuments.CsvRow> rows) {
        List<SafeDocuments.CsvRow> nonBlank = rows.stream()
                .filter(r -> r.cells().stream().anyMatch(c -> !c.isEmpty()))
                .toList();
        String headerFix = "1行目には見出し id,granularity,matchBy,pattern を書いてください。";
        if (nonBlank.isEmpty()) {
            checks.problem(null, "見出し", "基盤コード定義（CSV）が空です。", headerFix);
            return List.of();
        }
        SafeDocuments.CsvRow header = nonBlank.getFirst();
        if (!header.cells().equals(CSV_HEADER)) {
            checks.problem(
                    header.line(),
                    "見出し",
                    "見出しが「" + DisplayText.quote(String.join(",", header.cells()))
                            + "」で、id,granularity,matchBy,pattern ではありません。",
                    headerFix);
            return List.of();
        }
        for (SafeDocuments.CsvRow row : nonBlank.subList(1, nonBlank.size())) {
            readCsvRule(row);
        }
        return List.copyOf(rules);
    }

    private void readCsvRule(SafeDocuments.CsvRow row) {
        int number = ++ruleCount;
        String item = "rules[" + (number - 1) + "]";
        if (row.cells().size() != CSV_HEADER.size()) {
            checks.problem(
                    row.line(),
                    item,
                    "列の数が " + row.cells().size() + " で、4 ではありません。",
                    "各行は id,granularity,matchBy,pattern の4列にしてください（カンマを含む値は二重引用符で囲みます）。");
            return;
        }
        String idText = row.cells().get(0);
        String id = idText.isEmpty()
                ? claimId("rule-" + number, row.line(), item + ".id")
                : checkId(idText, row.line(), item + ".id");
        Granularity granularity = parseEnum(Granularity.class, row.cells().get(1));
        MatchBy matchBy = parseEnum(MatchBy.class, row.cells().get(2));
        if (granularity == null || matchBy == null || !PlatformRule.isAllowed(granularity, matchBy)) {
            checks.problem(
                    row.line(),
                    item + ".granularity",
                    "granularity と matchBy の組「" + DisplayText.quote(row.cells().get(1)) + ","
                            + DisplayText.quote(row.cells().get(2)) + "」は使えません。",
                    "大文字で、FILE,GLOB・CLASS,FQCN・CLASS,PACKAGE・CLASS,SUFFIX・CLASS,ANNOTATION・METHOD,SIGNATURE のどれかを書いてください。");
            return;
        }
        add(id, granularity, matchBy, row.cells().get(3), row.line(), item + ".pattern", row.line());
    }

    private static <E extends Enum<E>> @Nullable E parseEnum(Class<E> type, String text) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(text)) {
                return value;
            }
        }
        return null;
    }

    private @Nullable String checkId(String id, int line, String item) {
        if (!EntrypointDefinitionReader.ID.matcher(id).matches()) {
            checks.problem(line, item, "規則の id「" + DisplayText.quote(id) + "」の形が正しくありません。", idFix());
            return null;
        }
        return claimId(id, line, item);
    }

    private @Nullable String claimId(String id, int line, String item) {
        if (!ids.add(id)) {
            checks.problem(
                    line, item, "規則の id「" + id + "」が重複しています。", "id はファイルの中で一意にしてください（省いた id は rule-<規則の番号> になります）。");
            return null;
        }
        return id;
    }

    private static String idFix() {
        return "id は英数字・_・- の1〜64文字で書くか、省いてください。";
    }

    /** パターンを確かめて規則を足す（BR4.4）。id かパターンが誤りなら足さない。 */
    private void add(
            @Nullable String id,
            Granularity granularity,
            MatchBy matchBy,
            @Nullable String pattern,
            int line,
            String item,
            int ruleLine) {
        if (pattern == null) {
            return;
        }
        String problem = PatternCheck.check(matchBy, pattern);
        if (problem != null) {
            checks.problem(line, item, "パターン「" + DisplayText.quote(pattern) + "」の形が正しくありません。", problem);
            return;
        }
        if (id == null) {
            return;
        }
        rules.add(new PlatformRule(id, granularity, matchBy, pattern, file, ruleLine));
    }

    /** 当て方ごとの値の形（BR4.4）。 */
    static final class PatternCheck {

        private PatternCheck() {}

        /**
         * 値の形を確かめる。
         *
         * @param matchBy 当て方
         * @param pattern 値
         * @return 誤りなら直し方、正しければ null
         */
        static @Nullable String check(MatchBy matchBy, String pattern) {
            return switch (matchBy) {
                case GLOB -> checkGlob(pattern);
                case FQCN ->
                    isTypeName(pattern) ? null : "型の FQCN を「.」区切りで書いてください（入れ子の型は $ で区切ります。例：cherry.app.Outer$Inner）。";
                case ANNOTATION ->
                    isTypeName(pattern)
                            ? null
                            : "アノテーションは単純名ではなく FQCN で書いてください（例：org.springframework.context.annotation.Configuration）。";
                case PACKAGE -> isPackageName(pattern) ? null : "パッケージ名を「.」区切りで書いてください（例：cherry.app.common）。";
                case SUFFIX ->
                    !pattern.isEmpty() && pattern.codePoints().allMatch(PatternCheck::isIdentifierPart)
                            ? null
                            : "サフィックスには Java の識別子に使える文字だけを書いてください（例：Util）。";
                case SIGNATURE -> {
                    SignatureText.Result result = SignatureText.parse(pattern);
                    yield result.isValid() ? null : result.fix();
                }
            };
        }

        private static @Nullable String checkGlob(String pattern) {
            try {
                Glob.compile(pattern);
                return null;
            } catch (IllegalArgumentException e) {
                return "glob は対象ルートからの相対パスを / 区切りで書き、使えるのは **・*・? だけです（[ ]・{ }・\\・空の段は使えません。例：**/common/**/*.java）。";
            }
        }

        /** 識別子に使える文字（制御文字などの「無視できる文字」は除く）。 */
        private static boolean isIdentifierPart(int codePoint) {
            return Character.isJavaIdentifierPart(codePoint) && !Character.isIdentifierIgnorable(codePoint);
        }

        private static boolean isTypeName(String text) {
            return text.indexOf('.') > 0 && isDotted(text, true);
        }

        private static boolean isPackageName(String text) {
            return isDotted(text, false);
        }

        private static boolean isDotted(String text, boolean allowDollar) {
            if (text.isEmpty()) {
                return false;
            }
            for (String segment : text.split("\\.", -1)) {
                if (segment.isEmpty()
                        || !Character.isJavaIdentifierStart(segment.codePointAt(0))
                        || !segment.codePoints().allMatch(PatternCheck::isIdentifierPart)
                        || (!allowDollar && segment.indexOf('$') >= 0)) {
                    return false;
                }
            }
            return true;
        }
    }
}
