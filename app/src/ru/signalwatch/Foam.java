package ru.signalwatch;

final class Foam {
    static int at(int hour) {
        if (hour >= 23 || hour < 8) return 0;
        return hour < 12 ? 1 : 2;
    }
    static java.time.ZonedDateTime nextIcon(java.time.ZonedDateTime now) {
        int hour=now.getHour();
        return now.toLocalDate().plusDays(hour>=23?1:0)
            .atTime(switch(at(hour)){case 0 -> 8; case 1 -> 12; default -> 23;},0).atZone(now.getZone());
    }
    static int now() {
        return at(java.time.LocalTime.now().getHour());
    }
}
