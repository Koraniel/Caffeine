package ru.signalwatch;
import android.content.Context;
final class Texts {
    static int format(Context c){
        return c.getSharedPreferences("interface",0).getInt("format",0);
    }
    static boolean is24(Context c){
        int format=format(c);
        return format==0?android.text.format.DateFormat.is24HourFormat(c):format==24;
    }
    static String language(Context c){
        var prefs=c.getSharedPreferences("interface",0);
        return prefs.contains("english")?(prefs.getBoolean("english",false)?"en":"ru"):"system";
    }
    static boolean en(Context c){
        String mode=language(c);
        if(!mode.equals("system"))return mode.equals("en");
        var locales=c.getSystemService(android.app.LocaleManager.class).getSystemLocales();
        return locales.isEmpty()||!"ru".equals(locales.get(0).getLanguage());
    }
    static String pick(Context c,String ru,String english){return en(c)?english:ru;}
    static String status(Context c,String value){
        if(!en(c))return value;
        if(value.startsWith("Для @"))return "Enable Secretary Mode in @BotFather for "+value.split(" ")[1];
        return switch(value){
            case "Подключение к Telegram…" -> "Connecting to Telegram…";
            case "Не удалось открыть ключ. Подключите бота заново." -> "Could not access the key. Reconnect your bot.";
            case "Связь с Telegram установлена" -> "Connected to Telegram";
            case "Нет связи с Bot API. Повторяю подключение…" -> "Bot API unavailable. Reconnecting…";
            case "Telegram отклонил токен. Подключите бота заново." -> "Telegram rejected the token. Reconnect your bot.";
            case "Бот уже используется другим приложением. Создайте отдельного бота." -> "Another app is using this bot. Create a separate bot.";
            case "Telegram просит подождать. Подключусь автоматически." -> "Telegram requested a delay. Reconnecting automatically.";
            case "Ошибка обработки события. Повторю автоматически." -> "Event processing failed. Retrying automatically.";
            case "Android не разрешил автозапуск. Проверьте ограничения батареи." -> "Android blocked auto-start. Check battery restrictions.";
            case "Разрешите точные будильники" -> "Allow exact alarms";
            case "Ошибка звука" -> "Audio error";
            case "Ошибка запуска будильника" -> "Failed to start alarm";
            case "Рабочий аккаунт" -> "Work account";
            case "Личный аккаунт" -> "Personal account";
            default -> value;
        };
    }
}
