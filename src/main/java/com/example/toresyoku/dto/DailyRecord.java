package com.example.toresyoku.dto;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * ダッシュボードとやり取りする1日分の記録（GET / PUT /api/records）。
 *
 * <p>保存（PUT）は「その日の中身をまるごと送り直す」形。送られてこなかった行は消されたものとして扱う。
 *
 * @param weight 体重。空なら null（その日の体重記録を消す）
 * @param steps 歩数。空なら null（その日の歩数記録を消す）。0歩は記録として保存する。
 */
public record DailyRecord(
        @NotNull @PastOrPresent LocalDate date,
        @DecimalMin("30.0") @DecimalMax("200.0") Double weight,
        @NotNull @Size(max = 500) List<@NotNull @Valid Item> meals,
        @NotNull @Size(max = 500) List<@NotNull @Valid Item> workouts,
        @JsonDeserialize(using = StepsDeserializer.class) @Min(0) @Max(100000) Integer steps) {

    public DailyRecord(LocalDate date, Double weight, List<Item> meals, List<Item> workouts) {
        this(date, weight, meals, workouts, null);
    }

    /** 歩数だけは小数の切り捨てや文字列からの暗黙変換を受け付けない。 */
    public static class StepsDeserializer extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
                return (Integer) context.handleUnexpectedToken(Integer.class, parser);
            }
            return parser.getIntValue();
        }
    }

    /**
     * 食事1品・運動1種目。
     *
     * <p>食事区分と栄養素は食事だけ。運動で送られてきたら 400 にする（{@code DashboardRecordService}）。
     *
     * @param id       既存の行なら activity_log の id。画面で新しく足した行は null
     * @param calories 未入力なら null（集計に含めない）
     * @param mealType 朝食 / 昼食 / 夕食 / 間食。区分なしは null
     * @param proteinG 栄養素は g（0.1g 単位）。未入力なら null
     */
    public record Item(
            Long id,
            @NotBlank @Size(max = 100) String name,
            @Min(0) @Max(100000) Integer calories,
            @Pattern(regexp = "朝食|昼食|夕食|間食", message = "食事区分を選んでください") String mealType,
            @DecimalMin("0.0") @DecimalMax("99999.9") @Digits(integer = 5, fraction = 1) Double proteinG,
            @DecimalMin("0.0") @DecimalMax("99999.9") @Digits(integer = 5, fraction = 1) Double fatG,
            @DecimalMin("0.0") @DecimalMax("99999.9") @Digits(integer = 5, fraction = 1) Double carbohydratesG,
            @DecimalMin("0.0") @DecimalMax("99999.9") @Digits(integer = 5, fraction = 1) Double fiberG,
            @DecimalMin("0.0") @DecimalMax("99999.9") @Digits(integer = 5, fraction = 1) Double saltG) {

        /** 区分・栄養素なし（運動、または名前とカロリーだけの食事）。 */
        public Item(Long id, String name, Integer calories) {
            this(id, name, calories, null, null, null, null, null, null);
        }

        public boolean hasMealDetails() {
            return mealType != null || proteinG != null || fatG != null
                    || carbohydratesG != null || fiberG != null || saltG != null;
        }
    }
}

