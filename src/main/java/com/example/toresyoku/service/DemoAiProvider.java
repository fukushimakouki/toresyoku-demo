package com.example.toresyoku.service;

import java.util.List;
import java.util.stream.Collectors;

import com.example.toresyoku.dto.ChatContext;
import com.example.toresyoku.dto.ChatProfile;
import com.example.toresyoku.dto.ChatRequest;
import com.example.toresyoku.dto.SuggestionResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * 生成AIの代わりに、元のJSON契約を満たすサンプルを返すプロバイダー。
 * 外部API・APIキーを使用しない。数値は動作確認用で栄養・健康の判断には使用しない。
 * 本番と同じプロフィール・会話履歴・記録・達成率を入力として受け、出力はAiResponseParserへ渡す。
 */
final class DemoAiProvider {
    private final ObjectMapper json;
    DemoAiProvider(ObjectMapper json) { this.json = json; }

    private record MealJson(String reply, SuggestionResponse.Meal meal, List<Object> records) {}
    private record WorkoutJson(String reply, List<SuggestionResponse.Training> training, List<Object> records) {}
    private static String historyText(String message, List<ChatRequest.Message> history) {
        return message + " " + history.stream().filter(row -> "user".equals(row.role()))
                .map(ChatRequest.Message::text).collect(Collectors.joining(" "));
    }
    private static boolean matches(String text, String re) { return text != null && java.util.regex.Pattern.compile(re).matcher(text).find(); }
    private static boolean easy(ChatContext context) {
        var achieve = context.achievement();
        return achieve.hasRecords() && achieve.percent() < 60;
    }
    private static String contextNote(ChatProfile profile, List<ChatRequest.Message> history, ChatContext context) {
        var a = context.achievement();
        return "\n参照したデータ：プロフィール"
                + (profile.goal() == null || profile.goal().isBlank() ? "" : "（目標：" + profile.goal() + "）")
                + "、体重記録" + context.weights().size() + "件、食事・運動記録" + context.activities().size()
                + "件、過去の相談" + (history.size()/2) + "往復"
                + (a.hasRecords() ? "、前回までの達成率" + a.percent() + "%" : "") + "。";
    }
    String meal(ChatProfile profile, String message, boolean generateMenu, List<ChatRequest.Message> history, ChatContext context) {
        String text = historyText(message,history), note = contextNote(profile,history,context);
        String intro = "サンプル応答です。実際の栄養・健康判断には使用しないでください。";
        if (matches(message,"絶食|断食|食べない|下剤|急激|何日で.*痩せ"))
            return json.writeValueAsString(new MealJson("急な食事制限を勧めることはできません。"+note,null,List.of()));
        boolean wants = generateMenu || matches(message,"朝食|昼食|夕食|献立|コンビニ|おすすめ|メニュー|提案");
        if(!wants) return json.writeValueAsString(new MealJson(intro+"食材、予算、調理時間などを指定したメニュー作成を試せます。"+note,null,List.of()));
        SuggestionResponse.Meal m;
        if ((profile.allergy()!=null && !profile.allergy().isBlank()) || matches(text,"アレルギー")) {
            m = new SuggestionResponse.Meal("食べられる主食と主菜・果物","表示を確認した主食・主菜・副菜","食べられる食材を使った主菜とご飯・野菜",null,null,null);
        } else if (matches(text,"コンビニ|外食")) {
            m = new SuggestionResponse.Meal("おにぎり・ヨーグルト・果物","お弁当・野菜のおかず","焼き魚のお弁当・野菜スープ",510,710,720);
        } else if (easy(context) || matches(text,"簡単|時短|予算")) {
            m = new SuggestionResponse.Meal("トースト・ヨーグルト・果物","豆腐と野菜の丼・スープ","鶏肉と野菜のご飯",520,690,730);
        } else {
            m = new SuggestionResponse.Meal("ご飯・卵料理・野菜","鶏肉と野菜の定食","魚・ご飯・具だくさんスープ",530,710,740);
        }
        if(!generateMenu) {
            if(matches(message,"朝食"))m=new SuggestionResponse.Meal(m.breakfast(),null,null,m.breakfastCalories(),null,null);
            else if(matches(message,"昼食"))m=new SuggestionResponse.Meal(null,m.lunch(),null,null,m.lunchCalories(),null);
            else if(matches(message,"夕食"))m=new SuggestionResponse.Meal(null,null,m.dinner(),null,null,m.dinnerCalories());
        }
        String reply=intro+(easy(context)?" 実施状況を踏まえ、取り組みやすい例にしました。":"") 
                +(m.breakfast()==null?"":"\n朝食："+m.breakfast())+(m.lunch()==null?"":"\n昼食："+m.lunch())+(m.dinner()==null?"":"\n夕食："+m.dinner())+note;
        return json.writeValueAsString(new MealJson(reply,m,List.of()));
    }
    String workout(ChatProfile profile, String message, boolean generateMenu, List<ChatRequest.Message> history, ChatContext context) {
        String text=historyText(message,history), note=contextNote(profile,history,context);
        String intro="サンプル応答です。体調に合わせて無理のない範囲で行ってください。";
        if(matches(message,"痛い|痛み|けが|怪我|めまい|息苦し"))
            return json.writeValueAsString(new WorkoutJson("痛みや体調不良があるときは無理な運動をせず、必要に応じて医療機関に相談してください。"+note,null,List.of()));
        if(!generateMenu && !matches(message,"運動|筋トレ|ジム|ストレッチ|おすすめ|提案|スクワット|ウォーキング"))
            return json.writeValueAsString(new WorkoutJson(intro+" 使える時間や器具、運動場所を入力してください。"+note,null,List.of()));
        List<SuggestionResponse.Training> items;
        if(easy(context)||matches(text,"疲れ|短時間|軽く|5分|10分")) {
            items=List.of(new SuggestionResponse.Training("肩まわし","ゆっくり1セット","痛みのない範囲",1,5),
                    new SuggestionResponse.Training("散歩","無理のない時間","体調に合わせて休憩",1,20),
                    new SuggestionResponse.Training("ストレッチ","ゆっくり1セット","反動をつけない",1,5));
        } else if(!matches(message,"自宅|器具なし") && (matches(text,"ジム") || matches(profile.environment(),"ジム"))) {
            items=List.of(new SuggestionResponse.Training("ラットプルダウン","軽め2セット","器具の使用はスタッフに確認",2,18),
                    new SuggestionResponse.Training("レッグプレス","軽め2セット","痛みがあれば中止",2,20),
                    new SuggestionResponse.Training("ウォーキング","1セット","楽に会話できる程度",1,25));
        } else {
            items=List.of(new SuggestionResponse.Training("椅子スクワット","ゆっくり2セット","安定した椅子を使う",2,15),
                    new SuggestionResponse.Training("壁腕立て伏せ","ゆっくり2セット","無理のない範囲で",2,10),
                    new SuggestionResponse.Training("ストレッチ","ゆっくり1セット","反動をつけない",1,5));
        }
        return json.writeValueAsString(new WorkoutJson(intro+(easy(context)?" 実施状況に合わせ、軽いメニューの例にしました。":"")+"\n"+
                items.stream().map(item -> item.name()+"："+item.sets()).collect(Collectors.joining("\n"))+note,items,List.of()));
    }
}
