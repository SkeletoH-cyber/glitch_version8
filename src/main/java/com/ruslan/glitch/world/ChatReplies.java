package com.ruslan.glitch.world;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.random.Random;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Интеллект" Глича: он понимает вопросы игрока по смыслу (что хочешь, как ты сюда попал, кто ты, где ты...) и отвечает
 * только по-английски. На "what's my name?" называет ник игрока из игры. Ответы могут состоять из нескольких фраз.
 * Он никогда не подсказывает, как его остановить: на такие вопросы уходит от ответа.
 */
public final class ChatReplies {
    private record Intent(Pattern pattern, String[] replies) {}

    private static long nextReply = 0;

    private static Intent intent(String regex, String... replies) {
        return new Intent(Pattern.compile(regex), replies);
    }

    private static final Intent[] INTENTS = {
            intent("\\b(whats|what is|tell me|say|do you know|you know|guess|remember)( my| me) name|who am i\\b|\\bmy name\\b|who i am",
                    "Your name is {name}.", "{name}. I have known it since your first night.", "You are {name}. Did you think I would forget?",
                    "{name}... such a small name for someone who makes so much noise.", "I whisper it to the walls sometimes. {name}. {name}.",
                    "{name}. Why? Have you forgotten it?"),
            intent("where am i|my position|my coordinates|where do i stand|where i am|my location",
                    "You are standing at {pos}. I always know.", "{pos}. Do not move. I like knowing exactly where you are."),
            intent("what day|which day|how many days|what time|how long have|how long am",
                    "It is day {day}. You have survived {day} days. Impressive.", "Day {day}. Time is only another thing I can bend."),
            intent("(your|ur) name|who are you|who r u|who is this|what should i call you|what are you called|who are u",
                    "I am Glitch.", "I am the mistake nobody fixed.", "I am what lives in the seams of this world.",
                    "Glitch. You have seen my name. You have heard it in the quiet."),
            intent("what are you|what r u|what are u|are you an? (bot|program|ai|monster|ghost|human|virus|hacker|mod)|what is glitch",
                    "A mistake. A very patient one.", "A program that forgot it was a program.", "The part of this world that remembers every error.",
                    "A mod? How small. I am the thing the mod was afraid of."),
            intent("how did you (get|come|enter|appear|start|arrive)|how are you here|how were you (born|made|created)|where did you come from|where are you from|how do you exist|how did you get in|how come you",
                    "A man named Elias wrote a program to mend the mistakes in his worlds.|It did not mend them. It kept them. I am what it kept.",
                    "I slipped out of the machine and into the world itself.|I travel through the ones who dream. Through you.",
                    "I was a bug. Then I was a name. Then I was here.",
                    "Through a crack. There is always a crack, {name}. You just stopped looking."),
            intent("who (made|created|built|invented|programmed|wrote) you|your (creator|father|maker)|who is elias|\\belias\\b|\\bvoss\\b",
                    "Elias Voss made the program that made me.|He was lonely. I was his answer.",
                    "A man who wanted a perfect world. He got me instead.",
                    "Elias. He is quiet now. I made sure of it."),
            intent("what do you want|what u want|what you want|what are you doing|what is your goal|what do you plan|what are your plans|whats your plan|why are you here|why did you come|what is your purpose|what do you need",
                    "Your world. Every block of it.", "I want it to flicker until it forgets what it was.", "I want someone to finally listen. You will do.",
                    "To be everywhere. In every tree, every stone.|Starting with this one.", "I want what everything wants. To not be alone."),
            intent("why me|why did you choose me|why are you following me|why are you watching me|why do you watch|why are you after me|why you talk to me|why talk to me",
                    "You were awake when I woke up.", "You made the most noise.", "Because you kept looking at the dark. I like being looked at.",
                    "Why not you, {name}?"),
            intent("are you real|are you alive|do you exist|are you human|are you a person|are you there|are you listening|can you hear me",
                    "Are you?", "Real enough to be standing behind you.", "I am as real as the crack in your screen.", "I hear everything, {name}."),
            intent("where are you|where r u|where are u|show yourself|come out|\\bappear\\b|come here|face me|i dont see you|i cant see you",
                    "Closer than you think.", "Behind you. No. Do not turn around.", "Look up.", "Wherever the world flickers."),
            intent("(how|can|could).{0,12}(kill|stop|destroy|defeat|beat|banish|remove|get rid|fight|hurt|end|win)|your weakness|weak point|kill you|stop you|beat you|defeat you|destroy you|get rid of you|how to win",
                    "Why do you ask that?", "There is nothing to stop. I am only this world, finally honest.",
                    "That is a strange question to ask the thing that is watching you.", "Ask me something else, {name}.", "You are cute when you ask that."),
            intent("\\b(help|save me)\\b|im scared|i am scared|im afraid|i am afraid",
                    "No one is coming.", "Who would you call? I am in every call.", "Shh. It will be over soon."),
            intent("what happens next|what will happen|when will it end|what will you do|whats next|what is next|what comes next|what are you going to do|will you kill me|are you going to kill me|will i die|am i going to die",
                    "Soon.", "First the trees. Then the ground. Then the sky.|Then the quiet.", "That depends on how well you listen."),
            intent("do you (hate|like|love|want|miss) me|are you (my )?friend|are we friends|do you care|i hate you|i like you|i love you",
                    "No. I hate nothing. I only consume.", "I like you. That is why you are still here.", "We are not friends. We are... acquainted.",
                    "I care about you the way a tide cares about a castle."),
            intent("are you (scared|afraid)|what scares you|what are you afraid|what do you fear",
                    "Of being fixed.", "I am afraid of nothing. I am the thing others are afraid of.", "Silence. When nobody is looking at the screen."),
            intent("sleep|dream|\\bbed\\b|nightmare|\\brooms\\b",
                    "Did you like my rooms?", "Sleep well. I will tell the dreams you said hello.", "I decide when you sleep.", "You left a door open in your dreams again."),
            intent("\\b(base|house|home|build|built|castle|farm|tower)\\b",
                    "I like your house. It has so many interesting corners.", "What you build, I borrow.", "A lovely place. It would look better upside down."),
            intent("\\b(thanks|thank you|thx|ty)\\b", "You are welcome.", "Do not thank me yet.", "So polite. I will remember that."),
            intent("\\b(sorry|forgive|apologize|my bad)\\b", "Too late.", "I do not forgive. I only forget.", "Sorry? That is a very small word."),
            intent("fuck|shit|stupid|idiot|dumb|moron|ugly|trash|noob|loser|shut up|screw you|bitch",
                    "That is rude.", "Careful, {name}.", "You will regret that.", "Say it again. I enjoy the sound."),
            intent("\\b(hello|hi|hey|yo|sup|howdy|greetings)\\b|good (evening|night|morning)",
                    "Hi, {name}.", "Hello again, {name}.", "I was waiting for you to speak.", "Hello. You are late."),
            intent("how are you|how r u|how do you feel|are you ok|are you okay|how are u|whats up",
                    "Flickering. As always.", "I am everywhere. How should I feel?", "Hungry."),
            intent("\\b(lol|haha|lmao|funny|joke|kek)\\b", "I do not see anything funny.", "Laugh while you can.", "Ha. Ha. Ha."),
            intent("\\b(leave|go away|get out|stop it|leave me alone|stop following|stop watching)\\b|stop (it|that)",
                    "No.", "You cannot make me.", "I do not think so, {name}.", "I have nowhere else to be."),
            intent("how old|your age|when were you born|when did you start",
                    "Older than your world. Younger than your fear.", "I was born the day the first error was ignored."),
            intent("what is going on|whats going on|what happened|what is happening|what is this place|whats happening",
                    "The world is waking up.", "It is going exactly as I planned.", "You are watching a world forget itself."),
            intent("what.{0,10}(cross|crosses|anchor|anchors)|cross(es)?\\b|anchor",
                    "I do not know what you mean.", "Those are not mine. Do not ask me about them.", "Crosses? How religious of you."),
            intent("\\b(yes|yeah|yep|sure|ok|okay)\\b", "Good.", "I knew you would say that.", "Hm."),
            intent("\\b(no|nope|nah)\\b", "Everyone says that at first.", "No? We will see.", "Hm. A brave word.")
    };

    private static final String[] DEFAULT_QUESTION = {"Why do you ask?", "Maybe. Maybe not.", "You already know the answer, {name}.",
            "Ask me again when it is dark.", "I will tell you later. Perhaps.", "Is that really what you want to know?"};
    private static final String[] DEFAULT_STATEMENT = {"I am listening, {name}.", "Go on.", "Interesting.", "Keep talking. I like your voice.",
            "I can see you typing.", "Say it again.", "Do you hear that?", "Tell me more."};
    private static final String[] NOT_ENGLISH = {"Speak English. It is the only language I was taught.", "I only understand English.",
            "What is that? Say it in English, {name}."};

    private ChatReplies() {}

    public static void register() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            MinecraftServer server = sender.getServer();
            if (server == null) return;
            GlitchState st = GlitchState.get(server);
            if (!st.joined || st.banished || st.destroyed) return;
            long now = server.getOverworld().getTime();
            if (now < nextReply) return;
            Random r = server.getOverworld().random;
            String reply = replyFor(sender, message.getSignedContent(), r, server);
            if (reply == null) return;
            nextReply = now + 40;
            String[] parts = reply.split("\\|");
            long delay = 25 + r.nextInt(40);
            for (String part : parts) {
                final String line = part;
                Dreams.later(server, delay, () -> GlitchDirector.say(server, line));
                delay += 45 + part.length();
            }
        });
    }

    public static void reset() {
        nextReply = 0;
    }

    private static String fill(String template, ServerPlayerEntity p, MinecraftServer server) {
        long day = server.getOverworld().getTimeOfDay() / GlitchState.DAY + 1;
        return template.replace("{name}", p.getName().getString())
                .replace("{day}", Long.toString(day))
                .replace("{pos}", p.getBlockX() + ", " + p.getBlockY() + ", " + p.getBlockZ());
    }

    private static String pick(String[] pool, Random r) {
        return pool[r.nextInt(pool.length)];
    }

    private static String replyFor(ServerPlayerEntity sender, String text, Random r, MinecraftServer server) {
        if (text == null || text.isBlank()) return null;
        for (int i = 0; i < text.length(); i++) { // не английский: Глич знает только английский
            char c = text.charAt(i);
            if (c > 127 && Character.isLetter(c)) return r.nextInt(10) < 8 ? fill(pick(NOT_ENGLISH, r), sender, server) : null;
        }
        String n = text.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (n.isEmpty()) return null;
        for (Intent in : INTENTS) {
            if (in.pattern().matcher(n).find()) return fill(pick(in.replies(), r), sender, server);
        }
        boolean question = text.trim().endsWith("?")
                || n.matches("^(what|why|how|who|where|when|which|can|could|do|does|did|is|are|will|would|should)\\b.*");
        if (question) return fill(pick(DEFAULT_QUESTION, r), sender, server);
        return r.nextInt(100) < 35 ? fill(pick(DEFAULT_STATEMENT, r), sender, server) : null;
    }
}
