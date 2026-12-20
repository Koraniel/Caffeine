package ru.signalwatch;
final class Rules {
    enum Action { IGNORE, START, KEEP, CANCEL, RECORD }
    static String route(long owner,long peer){return owner+"_"+peer;}
    static String alarm(String route,long id){return route+"@"+id;}
    static int direction(long owner,long peer,long sender,boolean automatic){
        if(owner<=0||peer<=0||owner==peer||automatic)return 0;
        return sender==owner?1:sender==peer?-1:0;
    }
    static Action event(boolean selected,long chat,long source,long since,long date,long last,long message,
                        boolean outgoing,boolean active,boolean test){
        if(!selected||chat!=source||date<since||message<=last)return Action.IGNORE;
        if(outgoing)return active&&!test?Action.CANCEL:Action.RECORD;
        return active&&!test?Action.KEEP:Action.START;
    }
    static boolean resume(boolean unlocked,boolean observing,boolean hasToken){
        return unlocked&&observing&&hasToken;
    }
    static int resumeStep(long start,boolean test,long now,int previous){
        return phase(start,test,now,previous+1);
    }
    static long resumeAt(long start,boolean test,long now,int step){
        long due=when(start,test,step);
        if(due>now)return due;
        long delay=test?100:5000;
        return Math.min(now+delay,when(start,test,step+1)-1);
    }
    static long gap(boolean test){return test?5000:300000;}
    static long when(long base,boolean test,int step){return base+(2L+step)*gap(test);}
    static int phase(long base,boolean test,long now,int requested){
        return (int)Math.max(requested,(now-base)/gap(test)-2);
    }
}
