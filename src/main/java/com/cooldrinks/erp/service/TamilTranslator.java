package com.cooldrinks.erp.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline-first English -> Tamil translator for supermarket product names.
 * Combines a rich multi-word phrase & grocery/retail dictionary, unit conversion (g/kg/ml/l),
 * smart phonetic transliteration, caching, and reliable online translation with fallback.
 */
public final class TamilTranslator {

    private static final Map<String, String> PHRASE_DICT = new LinkedHashMap<>();
    private static final Map<String, String> WORD_DICT = new LinkedHashMap<>();
    private static final Map<String, String> ONLINE_CACHE = new ConcurrentHashMap<>();
    private static final Pattern TOKEN_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(kg|kgs|gm|gms|g|ml|ltr|l|pcs|pc|pack|pkt)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RS_PATTERN = Pattern.compile("\\b(?:rs\\.?|inr)\\s*(\\d+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE);
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofMillis(2500))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    static {
        // Multi-word phrases matched longest/first
        PHRASE_DICT.put("ponni boiled rice", "பொன்னி புழுங்கல் அரிசி");
        PHRASE_DICT.put("boiled rice", "புழுங்கல் அரிசி");
        PHRASE_DICT.put("basmati rice", "பாஸ்மதி அரிசி");
        PHRASE_DICT.put("raw rice", "பச்சரிசி");
        PHRASE_DICT.put("idli rice", "இட்லி அரிசி");
        PHRASE_DICT.put("groundnut oil", "கடலை எண்ணெய்");
        PHRASE_DICT.put("gingelly oil", "நல்லெண்ணெய்");
        PHRASE_DICT.put("sesame oil", "நல்லெண்ணெய்");
        PHRASE_DICT.put("coconut oil", "தேங்காய் எண்ணெய்");
        PHRASE_DICT.put("sunflower oil", "சூரியகாந்தி எண்ணெய்");
        PHRASE_DICT.put("castor oil", "விளக்கெண்ணெய்");
        PHRASE_DICT.put("palm oil", "பாமாயில்");
        PHRASE_DICT.put("cooking oil", "சமையல் எண்ணெய்");
        PHRASE_DICT.put("hair oil", "ஹேர் ஆயில்");
        PHRASE_DICT.put("mustard oil", "கடுகு எண்ணெய்");
        PHRASE_DICT.put("olive oil", "ஆலிவ் எண்ணெய்");
        PHRASE_DICT.put("toor dal", "துவரம் பருப்பு");
        PHRASE_DICT.put("moong dal", "பாசிப் பருப்பு");
        PHRASE_DICT.put("urad dal", "உளுத்தம் பருப்பு");
        PHRASE_DICT.put("chana dal", "கடலைப் பருப்பு");
        PHRASE_DICT.put("fried gram", "பொட்டுக்கடலை");
        PHRASE_DICT.put("turmeric powder", "மஞ்சள் தூள்");
        PHRASE_DICT.put("coriander powder", "மல்லித் தூள்");
        PHRASE_DICT.put("chilli powder", "மிளகாய் தூள்");
        PHRASE_DICT.put("chilly powder", "மிளகாய் தூள்");
        PHRASE_DICT.put("cumin powder", "சீரகத் தூள்");
        PHRASE_DICT.put("pepper powder", "மிளகுத் தூள்");
        PHRASE_DICT.put("sambar powder", "சாம்பார் பொடி");
        PHRASE_DICT.put("rasam powder", "ரசப் பொடி");
        PHRASE_DICT.put("kulambu powder", "குழம்பு பொடி");
        PHRASE_DICT.put("curry powder", "கறிப் பொடி");
        PHRASE_DICT.put("idli powder", "இட்லி பொடி");
        PHRASE_DICT.put("idli chilli powder", "இட்லி மிளகாய் பொடி");
        PHRASE_DICT.put("rice powder", "சாதப் பொடி");
        PHRASE_DICT.put("tomato rice powder", "தக்காளி சாதப் பொடி");
        PHRASE_DICT.put("lemon rice powder", "எலுமிச்சை சாதப் பொடி");
        PHRASE_DICT.put("chicken masala", "சிக்கன் மசாலா");
        PHRASE_DICT.put("mutton masala", "மட்டன் மசாலா");
        PHRASE_DICT.put("fish curry masala", "மீன் குழம்பு மசாலா");
        PHRASE_DICT.put("fish fry masala", "ஃபிஷ் ஃப்ரை மசாலா");
        PHRASE_DICT.put("egg curry masala", "எக் கறி மசாலா");
        PHRASE_DICT.put("biryani masala", "பிரியாணி மசாலா");
        PHRASE_DICT.put("garam masala", "கரம் மசாலா");
        PHRASE_DICT.put("chilli chicken masala", "சில்லி சிக்கன் மசாலா");
        PHRASE_DICT.put("payasam mix", "பாயாசம் மிக்ஸ்");
        PHRASE_DICT.put("wheat flour", "கோதுமை மாவு");
        PHRASE_DICT.put("rice flour", "அரிசி மாவு");
        PHRASE_DICT.put("gram flour", "கடலை மாவு");
        PHRASE_DICT.put("corn flour", "சோள மாவு");
        PHRASE_DICT.put("gold winner", "கோல்ட் வின்னர்");
        PHRASE_DICT.put("mr gold", "மிஸ்டர் கோல்ட்");
        PHRASE_DICT.put("mr. gold", "மிஸ்டர் கோல்ட்");
        PHRASE_DICT.put("aachi masala", "ஆச்சி மசாலா");
        PHRASE_DICT.put("sakthi masala", "சக்தி மசாலா");
        PHRASE_DICT.put("nail polish", "நெயில் பாலிஷ்");
        PHRASE_DICT.put("lip balm", "லிப் பாம்");
        PHRASE_DICT.put("hair clip", "ஹேர் கிளிப்");
        PHRASE_DICT.put("hair band", "ஹேர் பேண்ட்");
        PHRASE_DICT.put("hair pin", "ஹேர் பின்");
        PHRASE_DICT.put("face wash", "ஃபேஸ் வாஷ்");
        PHRASE_DICT.put("face powder", "ஃபேஸ் பவுடர்");
        PHRASE_DICT.put("sandal powder", "சந்தன பவுடர்");
        PHRASE_DICT.put("tooth powder", "பற்பொடி");
        PHRASE_DICT.put("tooth paste", "பற்பசை");
        PHRASE_DICT.put("dish wash", "பாத்திரம் கழுவும்");
        PHRASE_DICT.put("floor cleaner", "தரை கிளீனர்");
        PHRASE_DICT.put("detergent liquid", "சலவை திரவம்");
        PHRASE_DICT.put("detergent powder", "சலவைத் தூள்");
        PHRASE_DICT.put("feeding bottle", "பால் பாட்டில்");
        PHRASE_DICT.put("rose water", "ரோஸ் வாட்டர்");
        PHRASE_DICT.put("sandalwood paste", "சந்தன பேஸ்ட்");
        PHRASE_DICT.put("eye pencil", "ஐ பென்சில்");
        PHRASE_DICT.put("eyebrow razor", "ஐப்ரோ ரேசர்");
        PHRASE_DICT.put("bathroom wiper", "பாத்ரூம் வைப்பர்");
        PHRASE_DICT.put("lice comb", "ஈருளி");
        PHRASE_DICT.put("ice cream", "ஐஸ்கிரீம்");
        PHRASE_DICT.put("soft drink", "குளிர்பானம்");
        PHRASE_DICT.put("drinking water", "குடிநீர்");
        PHRASE_DICT.put("mineral water", "மினரல் வாட்டர்");
        PHRASE_DICT.put("mixed fruit", "மிக்ஸ்டு ஃப்ரூட்");
        PHRASE_DICT.put("tomato ketchup", "தக்காளி கெட்சப்");
        PHRASE_DICT.put("chilli sauce", "சில்லி சாஸ்");
        PHRASE_DICT.put("note book", "நோட்டுப் புத்தகம்");
        PHRASE_DICT.put("notebook", "நோட்டுப் புத்தகம்");
        PHRASE_DICT.put("pencil box", "பென்சில் பாக்ஸ்");
        PHRASE_DICT.put("sanitary napkin", "சானிட்டரி நாப்கின்");
        PHRASE_DICT.put("baby diaper", "பேபி டயபர்");
        PHRASE_DICT.put("baby soap", "பேபி சோப்பு");
        PHRASE_DICT.put("puffed rice", "பொரி");
        PHRASE_DICT.put("sweet potato", "சர்க்கரைவள்ளிக்கிழங்கு");
        PHRASE_DICT.put("bitter gourd", "பாகற்காய்");
        PHRASE_DICT.put("bottle gourd", "சுரைக்காய்");
        PHRASE_DICT.put("snake gourd", "புடலங்காய்");
        PHRASE_DICT.put("ridge gourd", "பீர்க்கங்காய்");
        PHRASE_DICT.put("ash gourd", "பூசணிக்காய்");
        PHRASE_DICT.put("green peas", "பச்சை பட்டாணி");
        PHRASE_DICT.put("sweet corn", "ஸ்வீட் கார்ன்");
        PHRASE_DICT.put("bay leaf", "பிரியாணி இலை");
        PHRASE_DICT.put("star anise", "அன்னாசிப்பூ");
        PHRASE_DICT.put("kasuri methi", "கஸ்தூரி மேத்தி");
        PHRASE_DICT.put("mysore pak", "மைசூர் பாக்");
        PHRASE_DICT.put("cream bun", "கிரீம் பன்");
        PHRASE_DICT.put("milk bread", "பால் பிரெட்");
        PHRASE_DICT.put("sweet bun", "ஸ்வீட் பன்");
        PHRASE_DICT.put("plum cake", "பிளம் கேக்");

        // Bakery, Snacks, Produce & Kirana Essentials
        WORD_DICT.put("bun", "பன்");
        WORD_DICT.put("buns", "பன்");
        WORD_DICT.put("rusk", "ரஸ்க்");
        WORD_DICT.put("pav", "பாவ்");
        WORD_DICT.put("toast", "டோஸ்ட்");
        WORD_DICT.put("puff", "பப்ஸ்");
        WORD_DICT.put("puffs", "பப்ஸ்");
        WORD_DICT.put("samosa", "சமோசா");
        WORD_DICT.put("cookie", "குக்கி");
        WORD_DICT.put("cookies", "குக்கீஸ்");
        WORD_DICT.put("wafer", "வேஃபர்");
        WORD_DICT.put("wafers", "வேஃபர்ஸ்");
        WORD_DICT.put("roti", "ரொட்டி");
        WORD_DICT.put("chapati", "சப்பாத்தி");
        WORD_DICT.put("parotta", "பரோட்டா");
        WORD_DICT.put("idli", "இட்லி");
        WORD_DICT.put("dosa", "தோசை");
        WORD_DICT.put("vada", "வடை");
        WORD_DICT.put("pongal", "பொங்கல்");
        WORD_DICT.put("upma", "உப்புமா");
        WORD_DICT.put("idiyappam", "இடியாப்பம்");
        WORD_DICT.put("appam", "ஆப்பம்");
        WORD_DICT.put("puttu", "புட்டு");
        WORD_DICT.put("laddu", "லட்டு");
        WORD_DICT.put("halwa", "அல்வா");
        WORD_DICT.put("jalebi", "ஜிலேபி");
        WORD_DICT.put("sev", "சேவ்");
        WORD_DICT.put("boondi", "பூந்தி");
        WORD_DICT.put("pakoda", "பக்கோடா");
        WORD_DICT.put("popcorn", "பாப்கார்ன்");
        WORD_DICT.put("corn", "சோளம்");
        WORD_DICT.put("cornflakes", "கார்ன்ஃப்ளேக்ஸ்");
        WORD_DICT.put("pasta", "பாஸ்தா");
        WORD_DICT.put("macaroni", "மக்ரோனி");
        WORD_DICT.put("poha", "அவல்");
        WORD_DICT.put("aval", "அவல்");
        WORD_DICT.put("pori", "பொரி");
        WORD_DICT.put("vadagam", "வடகம்");
        WORD_DICT.put("saffron", "குங்குமப்பூ");
        WORD_DICT.put("kesar", "குங்குமப்பூ");
        WORD_DICT.put("nutmeg", "ஜாதிக்காய்");
        WORD_DICT.put("ajwain", "ஓமம்");
        WORD_DICT.put("omam", "ஓமம்");
        WORD_DICT.put("sombu", "சோம்பு");
        WORD_DICT.put("kalpasi", "கல்பாசி");
        WORD_DICT.put("perungayam", "பெருங்காயம்");
        WORD_DICT.put("karuppatti", "கருப்பட்டி");
        WORD_DICT.put("kalkandu", "கல்கண்டு");
        WORD_DICT.put("panangalkandu", "பனங்கல்கண்டு");
        WORD_DICT.put("figs", "அத்திப்பழம்");
        WORD_DICT.put("walnut", "வால்நட்");
        WORD_DICT.put("pista", "பிஸ்தா");
        WORD_DICT.put("badam", "பாதாம்");
        WORD_DICT.put("pomegranate", "மாதுளை");
        WORD_DICT.put("watermelon", "தர்பூசணி");
        WORD_DICT.put("guava", "கொய்யா");
        WORD_DICT.put("pineapple", "அன்னாசி");
        WORD_DICT.put("jackfruit", "பலாப்பழம்");
        WORD_DICT.put("sapota", "சப்போட்டா");
        WORD_DICT.put("drumstick", "முருங்கைக்காய்");
        WORD_DICT.put("okra", "வெண்டைக்காய்");
        WORD_DICT.put("pumpkin", "பரங்கிக்காய்");
        WORD_DICT.put("radish", "முள்ளங்கி");
        WORD_DICT.put("beetroot", "பீட்ரூட்");
        WORD_DICT.put("spinach", "கீரை");
        WORD_DICT.put("mushroom", "காளான்");
        WORD_DICT.put("peas", "பட்டாணி");
        WORD_DICT.put("tapioca", "மரவள்ளிக்கிழங்கு");
        WORD_DICT.put("cup", "கப்");
        WORD_DICT.put("mug", "மக்");
        WORD_DICT.put("nut", "நட்");
        WORD_DICT.put("nuts", "நட்ஸ்");
        WORD_DICT.put("gum", "கம்");
        WORD_DICT.put("jug", "ஜக்");
        WORD_DICT.put("ice", "ஐஸ்");
        WORD_DICT.put("roll", "ரோல்");
        WORD_DICT.put("cone", "கோன்");
        WORD_DICT.put("fan", "ஃபேன்");
        WORD_DICT.put("van", "வேன்");
        WORD_DICT.put("can", "கேன்");
        WORD_DICT.put("pin", "பின்");
        WORD_DICT.put("matte", "மேட்");

        // Groceries, Staples & Grains
        WORD_DICT.put("milk", "பால்");
        WORD_DICT.put("curd", "தயிர்");
        WORD_DICT.put("buttermilk", "மோர்");
        WORD_DICT.put("butter", "வெண்ணெய்");
        WORD_DICT.put("ghee", "நெய்");
        WORD_DICT.put("cheese", "சீஸ்");
        WORD_DICT.put("paneer", "பன்னீர்");
        WORD_DICT.put("rice", "அரிசி");
        WORD_DICT.put("ponni", "பொன்னி");
        WORD_DICT.put("basmati", "பாஸ்மதி");
        WORD_DICT.put("boiled", "புழுங்கல்");
        WORD_DICT.put("raw", "பச்சரிசி");
        WORD_DICT.put("wheat", "கோதுமை");
        WORD_DICT.put("atta", "கோதுமை மாவு");
        WORD_DICT.put("flour", "மாவு");
        WORD_DICT.put("maida", "மைதா");
        WORD_DICT.put("rava", "ரவை");
        WORD_DICT.put("suji", "ரவை");
        WORD_DICT.put("sooji", "ரவை");
        WORD_DICT.put("ragi", "கேழ்வரகு");
        WORD_DICT.put("millet", "சிறுதானியம்");
        WORD_DICT.put("oats", "ஓட்ஸ்");
        WORD_DICT.put("sugar", "சர்க்கரை");
        WORD_DICT.put("jaggery", "வெல்லம்");
        WORD_DICT.put("salt", "உப்பு");
        WORD_DICT.put("crystal", "கல்");
        WORD_DICT.put("oil", "எண்ணெய்");
        WORD_DICT.put("oils", "எண்ணெய்");
        WORD_DICT.put("refined", "சுத்திகரிக்கப்பட்ட");
        WORD_DICT.put("sunflower", "சூரியகாந்தி");
        WORD_DICT.put("groundnut", "கடலை");
        WORD_DICT.put("coconut", "தேங்காய்");
        WORD_DICT.put("gingelly", "நல்லெண்ணெய்");
        WORD_DICT.put("sesame", "எள்");
        WORD_DICT.put("castor", "விளக்கெண்ணெய்");
        WORD_DICT.put("mustard", "கடுகு");
        WORD_DICT.put("cumin", "சீரகம்");
        WORD_DICT.put("fennel", "சோம்பு");
        WORD_DICT.put("fenugreek", "வெந்தயம்");
        WORD_DICT.put("cardamom", "ஏலக்காய்");
        WORD_DICT.put("clove", "கிராம்பு");
        WORD_DICT.put("cloves", "கிராம்பு");
        WORD_DICT.put("cinnamon", "பட்டை");
        WORD_DICT.put("pepper", "மிளகு");
        WORD_DICT.put("chilli", "மிளகாய்");
        WORD_DICT.put("chilly", "மிளகாய்");
        WORD_DICT.put("chili", "மிளகாய்");
        WORD_DICT.put("kashmiri", "காஷ்மீரி");
        WORD_DICT.put("turmeric", "மஞ்சள்");
        WORD_DICT.put("coriander", "மல்லி");
        WORD_DICT.put("tamarind", "புளி");
        WORD_DICT.put("garlic", "பூண்டு");
        WORD_DICT.put("ginger", "இஞ்சி");
        WORD_DICT.put("asafoetida", "பெருங்காயம்");
        WORD_DICT.put("curry", "கறி");
        WORD_DICT.put("leaves", "இலை");
        WORD_DICT.put("onion", "வெங்காயம்");
        WORD_DICT.put("onions", "வெங்காயம்");
        WORD_DICT.put("tomato", "தக்காளி");
        WORD_DICT.put("potato", "உருளைக்கிழங்கு");
        WORD_DICT.put("potatoes", "உருளைக்கிழங்கு");
        WORD_DICT.put("carrot", "கேரட்");
        WORD_DICT.put("carrots", "கேரட்");
        WORD_DICT.put("cabbage", "முட்டைகோஸ்");
        WORD_DICT.put("brinjal", "கத்திரிக்காய்");
        WORD_DICT.put("beans", "பீன்ஸ்");
        WORD_DICT.put("lemon", "எலுமிச்சை");
        WORD_DICT.put("apple", "ஆப்பிள்");
        WORD_DICT.put("banana", "வாழைப்பழம்");
        WORD_DICT.put("orange", "ஆரஞ்சு");
        WORD_DICT.put("mango", "மாம்பழம்");
        WORD_DICT.put("grapes", "திராட்சை");
        WORD_DICT.put("raisins", "உலர் திராட்சை");
        WORD_DICT.put("cashew", "முந்திரி");
        WORD_DICT.put("almond", "பாதாம்");
        WORD_DICT.put("almonds", "பாதாம்");
        WORD_DICT.put("pistachio", "பிஸ்தா");
        WORD_DICT.put("dates", "பேரீச்சம்பழம்");
        WORD_DICT.put("powder", "தூள்");
        WORD_DICT.put("masala", "மசாலா");
        WORD_DICT.put("mix", "மிக்ஸ்");
        WORD_DICT.put("sambar", "சாம்பார்");
        WORD_DICT.put("rasam", "ரசம்");
        WORD_DICT.put("kulambu", "குழம்பு");
        WORD_DICT.put("biryani", "பிரியாணி");
        WORD_DICT.put("biriyani", "பிரியாணி");
        WORD_DICT.put("chicken", "சிக்கன்");
        WORD_DICT.put("mutton", "மட்டன்");
        WORD_DICT.put("fish", "மீன்");
        WORD_DICT.put("fry", "ஃப்ரை");
        WORD_DICT.put("dal", "பருப்பு");
        WORD_DICT.put("dhal", "பருப்பு");
        WORD_DICT.put("pulses", "பருப்பு வகைகள்");
        WORD_DICT.put("toor", "துவரம்");
        WORD_DICT.put("moong", "பாசிப்");
        WORD_DICT.put("urad", "உளுந்து");
        WORD_DICT.put("chana", "கடலை");
        WORD_DICT.put("gram", "கடலை");
        WORD_DICT.put("peanuts", "வேர்க்கடலை");
        WORD_DICT.put("peanut", "வேர்க்கடலை");
        WORD_DICT.put("tea", "தேயிலை");
        WORD_DICT.put("coffee", "காபி");
        WORD_DICT.put("water", "தண்ணீர்");
        WORD_DICT.put("juice", "ஜூஸ்");
        WORD_DICT.put("soda", "சோடா");
        WORD_DICT.put("cola", "கோலா");
        WORD_DICT.put("drink", "பானம்");
        WORD_DICT.put("drinks", "பானங்கள்");
        WORD_DICT.put("biscuit", "பிஸ்கட்");
        WORD_DICT.put("biscuits", "பிஸ்கட்");
        WORD_DICT.put("bread", "பிரெட்");
        WORD_DICT.put("cake", "கேக்");
        WORD_DICT.put("chocolate", "சாக்லேட்");
        WORD_DICT.put("candy", "மிட்டாய்");
        WORD_DICT.put("sweet", "இனிப்பு");
        WORD_DICT.put("honey", "தேன்");
        WORD_DICT.put("jam", "ஜாம்");
        WORD_DICT.put("sauce", "சாஸ்");
        WORD_DICT.put("ketchup", "கெட்சப்");
        WORD_DICT.put("pickle", "ஊறுகாய்");
        WORD_DICT.put("papad", "அப்பளம்");
        WORD_DICT.put("appalam", "அப்பளம்");
        WORD_DICT.put("noodles", "நூடுல்ஸ்");
        WORD_DICT.put("vermicelli", "சேமியா");
        WORD_DICT.put("semiya", "சேமியா");
        WORD_DICT.put("payasam", "பாயாசம்");
        WORD_DICT.put("egg", "முட்டை");
        WORD_DICT.put("eggs", "முட்டை");
        WORD_DICT.put("chips", "சிப்ஸ்");
        WORD_DICT.put("mixture", "மிக்சர்");
        WORD_DICT.put("namkeen", "நம்கீன்");
        WORD_DICT.put("murukku", "முறுக்கு");

        // Personal Care, Soap, Shampoo, Cosmetics & Household
        WORD_DICT.put("soap", "சோப்பு");
        WORD_DICT.put("soaps", "சோப்பு");
        WORD_DICT.put("bar", "பார்");
        WORD_DICT.put("shampoo", "ஷாம்பு");
        WORD_DICT.put("conditioner", "கண்டிஷனர்");
        WORD_DICT.put("paste", "பேஸ்ட்");
        WORD_DICT.put("toothpaste", "பற்பசை");
        WORD_DICT.put("toothbrush", "பல் துலக்கி");
        WORD_DICT.put("brush", "பிரஷ்");
        WORD_DICT.put("detergent", "சலவைத் தூள்");
        WORD_DICT.put("liquid", "திரவம்");
        WORD_DICT.put("wash", "வாஷ்");
        WORD_DICT.put("cleaner", "கிளீனர்");
        WORD_DICT.put("phenyl", "பினைல்");
        WORD_DICT.put("scrub", "ஸ்க்ரப்");
        WORD_DICT.put("pad", "பேட்");
        WORD_DICT.put("cream", "கிரீம்");
        WORD_DICT.put("lotion", "லோஷன்");
        WORD_DICT.put("gel", "ஜெல்");
        WORD_DICT.put("moisturiser", "மாய்ஸ்சரைசர்");
        WORD_DICT.put("moisturizer", "மாய்ஸ்சரைசர்");
        WORD_DICT.put("face", "ஃபேஸ்");
        WORD_DICT.put("hair", "ஹேர்");
        WORD_DICT.put("skin", "சரும");
        WORD_DICT.put("body", "பாடி");
        WORD_DICT.put("baby", "பேபி");
        WORD_DICT.put("sandal", "சந்தனம்");
        WORD_DICT.put("sandalwood", "சந்தனம்");
        WORD_DICT.put("neem", "வேம்பு");
        WORD_DICT.put("aloe", "கற்றாழை");
        WORD_DICT.put("tulsi", "துளசி");
        WORD_DICT.put("rose", "ரோஸ்");
        WORD_DICT.put("jasmine", "மல்லிகை");
        WORD_DICT.put("lavender", "லாவெண்டர்");
        WORD_DICT.put("lime", "எலுமிச்சை");
        WORD_DICT.put("mint", "புதினா");
        WORD_DICT.put("papaya", "பப்பாளி");
        WORD_DICT.put("strawberry", "ஸ்ட்ராபெர்ரி");
        WORD_DICT.put("blueberry", "ப்ளூபெர்ரி");
        WORD_DICT.put("charcoal", "சார்கோல்");
        WORD_DICT.put("shikakai", "சீயக்காய்");
        WORD_DICT.put("vitamin", "வைட்டமின்");
        WORD_DICT.put("herbal", "மூலிகை");
        WORD_DICT.put("ayurvedic", "ஆயுர்வேத");
        WORD_DICT.put("natural", "இயற்கை");
        WORD_DICT.put("bangles", "வளையல்");
        WORD_DICT.put("bangle", "வளையல்");
        WORD_DICT.put("earrings", "கம்மல்");
        WORD_DICT.put("earring", "கம்மல்");
        WORD_DICT.put("pottu", "பொட்டு");
        WORD_DICT.put("bindi", "பொட்டு");
        WORD_DICT.put("kumkum", "குங்குமம்");
        WORD_DICT.put("lipstick", "லிப்ஸ்டிக்");
        WORD_DICT.put("eyeliner", "ஐலைனர்");
        WORD_DICT.put("razor", "ரேசர்");
        WORD_DICT.put("ribbon", "ரிப்பன்");
        WORD_DICT.put("clip", "கிளிப்");
        WORD_DICT.put("clips", "கிளிப்");
        WORD_DICT.put("band", "பேண்ட்");
        WORD_DICT.put("chain", "செயின்");
        WORD_DICT.put("necklace", "நெக்லஸ்");
        WORD_DICT.put("ring", "ரிங்");
        WORD_DICT.put("mirror", "கண்ணாடி");
        WORD_DICT.put("comb", "சீப்பு");
        WORD_DICT.put("mehndi", "மெஹந்தி");
        WORD_DICT.put("mehandi", "மெஹந்தி");
        WORD_DICT.put("diaper", "டயபர்");
        WORD_DICT.put("diapers", "டயபர்");
        WORD_DICT.put("sanitary", "சானிட்டரி");
        WORD_DICT.put("napkin", "நாப்கின்");
        WORD_DICT.put("napkins", "நாப்கின்");

        // Stationery & General
        WORD_DICT.put("pen", "பேனா");
        WORD_DICT.put("pencil", "பென்சில்");
        WORD_DICT.put("eraser", "ரப்பர்");
        WORD_DICT.put("sharpener", "ஷார்ப்னர்");
        WORD_DICT.put("scale", "ஸ்கேல்");
        WORD_DICT.put("ruler", "ஸ்கேல்");
        WORD_DICT.put("book", "புத்தகம்");
        WORD_DICT.put("marker", "மார்க்கர்");
        WORD_DICT.put("crayon", "கிரேயான்");
        WORD_DICT.put("crayons", "கிரேயான்ஸ்");
        WORD_DICT.put("glue", "பசை");
        WORD_DICT.put("tape", "டேப்");
        WORD_DICT.put("paper", "காகிதம்");
        WORD_DICT.put("file", "ஃபைல்");
        WORD_DICT.put("bag", "பை");
        WORD_DICT.put("toy", "பொம்மை");
        WORD_DICT.put("toys", "பொம்மைகள்");
        WORD_DICT.put("vehicles", "வண்டிகள்");
        WORD_DICT.put("battery", "பேட்டரி");

        // Popular Retail Brands (exact Tamil brand spelling)
        WORD_DICT.put("aachi", "ஆச்சி");
        WORD_DICT.put("sakthi", "சக்தி");
        WORD_DICT.put("mamis", "மாமிஸ்");
        WORD_DICT.put("mantra", "மந்த்ரா");
        WORD_DICT.put("idhayam", "இதயம்");
        WORD_DICT.put("parachute", "பாராசூட்");
        WORD_DICT.put("dabur", "டாபர்");
        WORD_DICT.put("amla", "ஆம்லா");
        WORD_DICT.put("vatika", "வாடிகா");
        WORD_DICT.put("vvd", "விவிடி");
        WORD_DICT.put("aswini", "அஸ்வினி");
        WORD_DICT.put("indulekha", "இந்துலேகா");
        WORD_DICT.put("dettol", "டெட்டால்");
        WORD_DICT.put("hamam", "ஹமாம்");
        WORD_DICT.put("lux", "லக்ஸ்");
        WORD_DICT.put("lifebuoy", "லைஃப்பாய்");
        WORD_DICT.put("pears", "பியர்ஸ்");
        WORD_DICT.put("dove", "டவ்");
        WORD_DICT.put("medimix", "மெடிமிக்ஸ்");
        WORD_DICT.put("gokul", "கோகுல்");
        WORD_DICT.put("santoor", "சந்தூர்");
        WORD_DICT.put("cinthol", "சின்தால்");
        WORD_DICT.put("mysore", "மைசூர்");
        WORD_DICT.put("margo", "மார்கோ");
        WORD_DICT.put("vivel", "விவெல்");
        WORD_DICT.put("liril", "லிரில்");
        WORD_DICT.put("sunlight", "சன்லைட்");
        WORD_DICT.put("chandrika", "சந்திரிகா");
        WORD_DICT.put("himalaya", "ஹிமாலயா");
        WORD_DICT.put("mamaearth", "மாமாஎர்த்");
        WORD_DICT.put("ponds", "பாண்ட்ஸ்");
        WORD_DICT.put("lakme", "லாக்மே");
        WORD_DICT.put("vaseline", "வாசலின்");
        WORD_DICT.put("colgate", "கோல்கேட்");
        WORD_DICT.put("pepsodent", "பெப்சோடென்ட்");
        WORD_DICT.put("vim", "விம்");
        WORD_DICT.put("exo", "எக்ஸோ");
        WORD_DICT.put("surf", "சர்ஃப்");
        WORD_DICT.put("ariel", "ஏரியல்");
        WORD_DICT.put("tide", "டைட்");
        WORD_DICT.put("rin", "ரின்");
        WORD_DICT.put("wheel", "வீல்");
        WORD_DICT.put("kissan", "கிசான்");
        WORD_DICT.put("horlicks", "ஹார்லிக்ஸ்");
        WORD_DICT.put("boost", "பூஸ்ட்");
        WORD_DICT.put("bru", "ப்ரூ");
        WORD_DICT.put("sunrise", "சன்ரைஸ்");
        WORD_DICT.put("karthika", "கார்த்திகா");
        WORD_DICT.put("clinic", "கிளினிக்");
        WORD_DICT.put("meera", "மீரா");
        WORD_DICT.put("chick", "சிக்");
        WORD_DICT.put("chik", "சிக்");
        WORD_DICT.put("sunsilk", "சன்சில்க்");
        WORD_DICT.put("pantene", "பான்டீன்");
        WORD_DICT.put("garnier", "கார்னியர்");
        WORD_DICT.put("veet", "வீட்");
        WORD_DICT.put("nycil", "நைசில்");
        WORD_DICT.put("spinz", "ஸ்பின்ஸ்");
        WORD_DICT.put("maggi", "மேகி");
        WORD_DICT.put("yippee", "இப்பி");
        WORD_DICT.put("britannia", "பிரிட்டானியா");
        WORD_DICT.put("parle", "பார்லே");
        WORD_DICT.put("sunfeast", "சன்ஃபீஸ்ட்");

        // Colors, Sizes, Pack descriptors
        WORD_DICT.put("gold", "கோல்ட்");
        WORD_DICT.put("silver", "சில்வர்");
        WORD_DICT.put("blue", "நீலம்");
        WORD_DICT.put("green", "பச்சை");
        WORD_DICT.put("red", "சிவப்பு");
        WORD_DICT.put("white", "வெள்ளை");
        WORD_DICT.put("black", "கருப்பு");
        WORD_DICT.put("pink", "பிங்க்");
        WORD_DICT.put("yellow", "மஞ்சள்");
        WORD_DICT.put("fresh", "ஃபிரெஷ்");
        WORD_DICT.put("pure", "சுத்தமான");
        WORD_DICT.put("special", "ஸ்பெஷல்");
        WORD_DICT.put("super", "சூப்பர்");
        WORD_DICT.put("mini", "மினி");
        WORD_DICT.put("small", "சிறியது");
        WORD_DICT.put("medium", "நடுத்தரம்");
        WORD_DICT.put("big", "பெரியது");
        WORD_DICT.put("large", "பெரியது");
        WORD_DICT.put("extra", "எக்ஸ்ட்ரா");
        WORD_DICT.put("family", "ஃபேமிலி");
        WORD_DICT.put("premium", "பிரீமியம்");
        WORD_DICT.put("classic", "கிளாசிக்");
        WORD_DICT.put("original", "ஒரிஜினல்");
        WORD_DICT.put("advanced", "அட்வான்ஸ்ட்");
        WORD_DICT.put("bright", "பிரைட்");
        WORD_DICT.put("glow", "குளோ");
        WORD_DICT.put("cool", "கூல்");
        WORD_DICT.put("hot", "ஹாட்");
        WORD_DICT.put("spicy", "காரமான");
        WORD_DICT.put("single", "சிங்கிள்");
        WORD_DICT.put("piece", "பீஸ்");
        WORD_DICT.put("pieces", "பீஸ்");
        WORD_DICT.put("pcs", "பீஸ்");
        WORD_DICT.put("pack", "பேக்");
        WORD_DICT.put("pkt", "பாக்கெட்");
        WORD_DICT.put("packet", "பாக்கெட்");
        WORD_DICT.put("pouch", "பவுச்");
        WORD_DICT.put("sachet", "சஷே");
        WORD_DICT.put("strip", "சரம்");
        WORD_DICT.put("bottle", "பாட்டில்");
        WORD_DICT.put("jar", "ஜார்");
        WORD_DICT.put("tin", "டின்");
        WORD_DICT.put("tub", "டப்");
        WORD_DICT.put("tube", "டியூப்");
        WORD_DICT.put("box", "பாக்ஸ்");
        WORD_DICT.put("combo", "காம்போ");
        WORD_DICT.put("free", "இலவசம்");
        WORD_DICT.put("new", "புதிய");
        WORD_DICT.put("plus", "பிளஸ்");
        WORD_DICT.put("plastic", "பிளாஸ்டிக்");
        WORD_DICT.put("metal", "மெட்டல்");
        WORD_DICT.put("matte", "மேட்");
        WORD_DICT.put("glitter", "கிளிட்டர்");
        WORD_DICT.put("finish", "பினிஷ்");
        WORD_DICT.put("wet", "ஈர");
    }

    private TamilTranslator() {}

    /** Instant offline English-to-Tamil conversion (phrase dict + dictionary + unit conversion + phonetic transliteration). */
    public static String translateOffline(String english) {
        if (english == null || english.trim().isEmpty()) return "";

        String work = " " + english.trim() + " ";

        // Normalize Rs.10 -> ₹10
        work = RS_PATTERN.matcher(work).replaceAll(" ₹$1 ");

        // Normalize unit tokens like "500 ml" -> "500மி.லி"
        StringBuffer unitNormalized = new StringBuffer();
        Matcher m = TOKEN_PATTERN.matcher(work);
        while (m.find()) {
            String num = m.group(1);
            String u = m.group(2).toLowerCase();
            String taUnit = switch (u) {
                case "kg", "kgs" -> "கிலோ";
                case "g", "gm", "gms" -> "கி";
                case "ml" -> "மி.லி";
                case "l", "ltr" -> "லி";
                case "pcs", "pc" -> "பீஸ்";
                case "pack", "pkt" -> "பேக்";
                default -> u;
            };
            m.appendReplacement(unitNormalized, Matcher.quoteReplacement(" " + num + taUnit + " "));
        }
        m.appendTail(unitNormalized);
        String text = unitNormalized.toString().trim();

        // Replace multi-word phrases cleanly (case-insensitive whole phrase)
        String lowerText = text.toLowerCase();
        for (Map.Entry<String, String> entry : PHRASE_DICT.entrySet()) {
            String p = entry.getKey();
            if (lowerText.contains(p)) {
                text = Pattern.compile("(?i)\\b" + Pattern.quote(p) + "\\b")
                        .matcher(text)
                        .replaceAll(Matcher.quoteReplacement(entry.getValue()));
                lowerText = text.toLowerCase();
            }
        }

        String[] words = text.trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(" ");

            if (containsTamil(w) || w.matches("[₹0-9.+\\-/%(),]+")) {
                out.append(w);
                continue;
            }

            // Preserve leading/trailing punctuation such as "(", ")" or ","
            String prefix = "";
            String suffix = "";
            String core = w;
            while (!core.isEmpty() && "([{\"'+".indexOf(core.charAt(0)) >= 0) {
                prefix += core.charAt(0);
                core = core.substring(1);
            }
            while (!core.isEmpty() && ")]}\"',.;!?%".indexOf(core.charAt(core.length() - 1)) >= 0) {
                suffix = core.charAt(core.length() - 1) + suffix;
                core = core.substring(0, core.length() - 1);
            }

            if (core.isEmpty() || containsTamil(core) || core.matches("[₹0-9.+\\-/%]+")) {
                out.append(prefix).append(core).append(suffix);
                continue;
            }

            // Handle slash/hyphen compound tokens like "Oil/Shampoo" or "12+1"
            if (core.contains("/") || core.contains("-")) {
                String sep = core.contains("/") ? "/" : "-";
                String[] parts = core.split(Pattern.quote(sep));
                StringBuilder joined = new StringBuilder();
                for (int i = 0; i < parts.length; i++) {
                    if (i > 0) joined.append(sep);
                    joined.append(translateSingleWord(parts[i]));
                }
                out.append(prefix).append(joined).append(suffix);
            } else {
                out.append(prefix).append(translateSingleWord(core)).append(suffix);
            }
        }
        return out.toString().trim();
    }

    private static String translateSingleWord(String core) {
        if (core == null || core.isBlank()) return core;
        if (containsTamil(core) || core.matches("[₹0-9.+%]+")) return core;
        String lower = core.toLowerCase().replaceAll("[^a-z]", "");
        if (!lower.isEmpty() && WORD_DICT.containsKey(lower)) {
            return WORD_DICT.get(lower);
        }
        return transliterateWord(core);
    }

    /**
     * Translates offline immediately, then attempts non-blocking online translation for higher accuracy.
     * Both callbacks run on background/caller-safe flow; caller should wrap UI updates in Platform.runLater.
     */
    public static void translateAsync(String english, Consumer<String> onResult) {
        if (english == null || english.trim().isEmpty()) {
            onResult.accept("");
            return;
        }
        String trimmed = english.trim();
        String cached = ONLINE_CACHE.get(trimmed.toLowerCase());
        if (cached != null && containsTamil(cached)) {
            onResult.accept(cached);
            return;
        }

        String offline = translateOffline(trimmed);
        onResult.accept(offline);

        Thread t = new Thread(() -> {
            String online = fetchOnlineTamil(trimmed);
            if (online != null && !online.isBlank() && containsTamil(online)) {
                ONLINE_CACHE.put(trimmed.toLowerCase(), online.trim());
                onResult.accept(online.trim());
            }
        }, "tamil-translate");
        t.setDaemon(true);
        t.start();
    }

    /** Synchronous translation helper (online with offline fallback). */
    public static String translateBest(String english) {
        if (english == null || english.trim().isEmpty()) return "";
        String trimmed = english.trim();
        String cached = ONLINE_CACHE.get(trimmed.toLowerCase());
        if (cached != null && containsTamil(cached)) return cached;
        String online = fetchOnlineTamil(trimmed);
        if (online != null && !online.isBlank() && containsTamil(online)) {
            ONLINE_CACHE.put(trimmed.toLowerCase(), online.trim());
            return online.trim();
        }
        return translateOffline(trimmed);
    }

    static String fetchOnlineTamil(String text) {
        String c5 = fetchClients5GoogleTranslate(text);
        if (c5 != null && containsTamil(c5)) {
            return c5;
        }
        String googleRes = fetchGoogleTranslate(text);
        if (googleRes != null && containsTamil(googleRes)) {
            return googleRes;
        }
        String myMem = fetchMyMemoryTranslate(text);
        if (myMem != null && containsTamil(myMem)) {
            return myMem;
        }
        return null;
    }

    private static String fetchClients5GoogleTranslate(String text) {
        try {
            String encoded = URLEncoder.encode(text, StandardCharsets.UTF_8);
            String url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=en&tl=ta&q=" + encoded;
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                    .header("Accept", "application/json, text/plain, */*")
                    .timeout(Duration.ofMillis(3500))
                    .GET()
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200 || resp.body() == null) return null;
            return parseClients5Json(resp.body());
        } catch (Exception ignored) {
            return null;
        }
    }

    static String parseClients5Json(String body) {
        if (body == null) return null;
        String b = body.trim();
        if (!b.startsWith("[")) return null;
        Matcher m = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(b);
        while (m.find()) {
            String decoded = unescapeJsonString(m.group(1)).trim();
            if (!decoded.isEmpty() && containsTamil(decoded)) {
                return decoded;
            }
        }
        return null;
    }

    private static String fetchGoogleTranslate(String text) {
        try {
            String encoded = URLEncoder.encode(text, StandardCharsets.UTF_8);
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=ta&dt=t&q=" + encoded;
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Accept", "application/json, text/plain, */*")
                    .timeout(Duration.ofMillis(3500))
                    .GET()
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) return null;
            return parseGoogleTranslateJson(resp.body());
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Extracts every translated clause inside root JSON array element 0 cleanly without fragile substring skips. */
    static String parseGoogleTranslateJson(String body) {
        if (body == null || body.isBlank() || !body.trim().startsWith("[")) return null;
        int n = body.length();
        // Locate first outer element `[` -> second `[` -> each inner `["translated", ...]`
        int i = 0;
        int depth = 0;
        StringBuilder sb = new StringBuilder();
        boolean inString = false;
        boolean escape = false;
        boolean readingTarget = false;
        StringBuilder currentStr = new StringBuilder();
        int outerArrayIdx = 0;

        while (i < n) {
            char c = body.charAt(i);
            if (inString) {
                if (escape) {
                    switch (c) {
                        case 'n' -> currentStr.append(' ');
                        case 't' -> currentStr.append(' ');
                        case '"' -> currentStr.append('"');
                        case '\\' -> currentStr.append('\\');
                        case 'u' -> {
                            if (i + 4 < n) {
                                try {
                                    currentStr.append((char) Integer.parseInt(body.substring(i + 1, i + 5), 16));
                                    i += 4;
                                } catch (NumberFormatException ignored) {}
                            }
                        }
                        default -> currentStr.append(c);
                    }
                    escape = false;
                } else if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inString = false;
                    if (readingTarget && depth == 3) {
                        sb.append(currentStr);
                        readingTarget = false;
                    }
                } else {
                    currentStr.append(c);
                }
            } else {
                if (c == '[') {
                    depth++;
                    if (depth == 3 && outerArrayIdx == 0) {
                        // Start of a translation tuple ["Tamil", "English", ...]
                        readingTarget = true;
                    }
                } else if (c == ']') {
                    if (depth == 2 && outerArrayIdx == 0) {
                        // Finished root[0] (all translated clauses)
                        break;
                    }
                    depth--;
                    readingTarget = false;
                } else if (c == ',' && depth == 1) {
                    outerArrayIdx++;
                } else if (c == ',' && depth == 3) {
                    readingTarget = false;
                } else if (c == '"') {
                    inString = true;
                    currentStr.setLength(0);
                }
            }
            i++;
        }
        String res = sb.toString().replaceAll("\\s+", " ").trim();
        return res.isEmpty() ? null : res;
    }

    private static String fetchMyMemoryTranslate(String text) {
        try {
            String encoded = URLEncoder.encode(text, StandardCharsets.UTF_8);
            String url = "https://api.mymemory.translated.net/get?q=" + encoded + "&langpair=en%7Cta";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "AnnachiPOS/1.0")
                    .timeout(Duration.ofMillis(3500))
                    .GET()
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200 || resp.body() == null) return null;
            Matcher m = Pattern.compile("\"translatedText\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(resp.body());
            if (m.find()) {
                String val = unescapeJsonString(m.group(1)).trim();
                return val.isEmpty() ? null : val;
            }
        } catch (Exception ignored) {}
        return null;
    }

    static String unescapeJsonString(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char nxt = raw.charAt(i + 1);
                switch (nxt) {
                    case 'n', 't', 'r' -> { sb.append(' '); i++; }
                    case '"' -> { sb.append('"'); i++; }
                    case '\\' -> { sb.append('\\'); i++; }
                    case '/' -> { sb.append('/'); i++; }
                    case 'u' -> {
                        if (i + 5 < raw.length()) {
                            try {
                                sb.append((char) Integer.parseInt(raw.substring(i + 2, i + 6), 16));
                                i += 5;
                            } catch (NumberFormatException ignored) {
                                sb.append(c);
                            }
                        } else {
                            sb.append(c);
                        }
                    }
                    default -> { sb.append(nxt); i++; }
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static boolean containsTamil(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0B80' && c <= '\u0BFF') return true;
        }
        return false;
    }

    /** Phonetic English -> Tamil script transliteration for brand/proper names. */
    private static String transliterateWord(String raw) {
        String s = raw.toLowerCase();
        StringBuilder sb = new StringBuilder();
        int i = 0;
        boolean startOfWord = true;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (!Character.isLetter(c)) {
                sb.append(c);
                i++;
                startOfWord = true;
                continue;
            }

            // Silent trailing 'e' after consonant(s) (e.g. cake -> கேக், lime -> லைம்)
            if (c == 'e' && i == s.length() - 1 && i >= 2) {
                break;
            }

            // 4-letter common English endings
            if (s.startsWith("tion", i)) {
                sb.append("ஷன்");
                i += 4;
                startOfWord = false;
                continue;
            }

            // 2-letter consonant clusters
            String two = (i + 1 < s.length()) ? s.substring(i, i + 2) : "";
            String cons = null;
            int step = 1;
            switch (two) {
                case "sh" -> { cons = "ஷ"; step = 2; }
                case "ch" -> { cons = "ச"; step = 2; }
                case "th", "dh" -> { cons = "த"; step = 2; }
                case "bh" -> { cons = "ப"; step = 2; }
                case "gh" -> { cons = "க"; step = 2; }
                case "kh" -> { cons = "க"; step = 2; }
                case "ph" -> { cons = "ஃப"; step = 2; }
                case "ck" -> { cons = "க"; step = 2; }
                case "qu" -> { cons = "க்வ"; step = 2; }
                case "ng" -> { cons = "ங்க"; step = 2; }
                case "nj" -> { cons = "ஞ்ச"; step = 2; }
                default -> {}
            }

            if (cons == null) {
                char next = (i + 1 < s.length()) ? s.charAt(i + 1) : '\0';
                cons = switch (c) {
                    case 'k', 'q' -> "க";
                    case 'c' -> (next == 'e' || next == 'i' || next == 'y') ? "ச" : "க";
                    case 'g' -> "க";
                    case 'j' -> "ஜ";
                    case 't', 'd' -> "ட";
                    case 'n' -> "ன";
                    case 'p', 'b' -> "ப";
                    case 'f' -> "ஃப";
                    case 'm' -> "ம";
                    case 'y' -> "ய";
                    case 'r' -> "ர";
                    case 'l' -> "ல";
                    case 'v', 'w' -> "வ";
                    case 's' -> "ச";
                    case 'z' -> "ஸ";
                    case 'h' -> "ஹ";
                    case 'x' -> "க்ஸ";
                    default -> null;
                };
            }

            if (cons != null) {
                i += step;
                if (step == 1 && i < s.length() && s.charAt(i) == c && "lmnprtbdks".indexOf(c) >= 0) {
                    i++;
                }
                String v = readVowel(s, i);
                if (v != null) {
                    // Check magic-e at word end (e.g. a_e -> ே, i_e -> ை, o_e -> ோ, u_e -> ூ)
                    boolean magicE = v.length() == 1 && i + 2 == s.length() - 1 && s.charAt(s.length() - 1) == 'e';
                    boolean silentTrailingE = v.equals("e") && i == s.length() - 1 && i >= 2;
                    if (silentTrailingE) {
                        sb.append(cons).append("்");
                        i++;
                    } else if (magicE) {
                        String longMatra = switch (v.charAt(0)) {
                            case 'a' -> "ே";
                            case 'i' -> "ை";
                            case 'o' -> "ோ";
                            case 'u' -> "ூ";
                            default -> vowelMatra(v);
                        };
                        sb.append(cons).append(longMatra);
                        i += v.length();
                    } else if (v.equals("u") && isShortClosedU(s, i)) {
                        // English short 'u' (bun -> பன், cup -> கப், nut -> நட்) sounds like short அ
                        sb.append(cons);
                        i += 1;
                    } else {
                        String matra = vowelMatra(v);
                        sb.append(cons).append(matra);
                        i += v.length();
                    }
                } else {
                    sb.append(cons).append("்");
                }
                startOfWord = false;
            } else {
                String v = readVowel(s, i);
                if (v != null) {
                    sb.append(startOfWord ? independentVowel(v) : vowelMatra(v));
                    i += v.length();
                } else {
                    i++;
                }
                startOfWord = false;
            }
        }
        return sb.toString();
    }

    private static boolean isShortClosedU(String s, int uIndex) {
        if (uIndex + 1 >= s.length()) return false;
        char c1 = s.charAt(uIndex + 1);
        if (!Character.isLetter(c1) || "aeiouy".indexOf(c1) >= 0) return false;
        // e.g. super / sugar keep u/oo sound before l/r or when followed by vowel + r
        if (uIndex + 2 >= s.length()) return true; // CVC like bun, cup, tub, nut, gum, sun
        char c2 = s.charAt(uIndex + 2);
        return "aeiouy".indexOf(c2) < 0; // CVCC like mustard, butter, biscuit
    }

    private static String readVowel(String s, int i) {
        if (i >= s.length()) return null;
        if (i + 1 < s.length()) {
            String two = s.substring(i, i + 2);
            if (two.equals("aa") || two.equals("ee") || two.equals("oo") || two.equals("ai") || two.equals("au") || two.equals("ou") || two.equals("ea")) {
                return two;
            }
        }
        char c = s.charAt(i);
        if (c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u') return String.valueOf(c);
        return null;
    }

    private static String independentVowel(String v) {
        return switch (v) {
            case "a" -> "அ";
            case "aa" -> "ஆ";
            case "i" -> "இ";
            case "ee", "ea" -> "ஈ";
            case "u" -> "உ";
            case "oo" -> "ஊ";
            case "e" -> "எ";
            case "ai" -> "ஐ";
            case "o" -> "ஒ";
            case "au", "ou" -> "ஔ";
            default -> "அ";
        };
    }

    private static String vowelMatra(String v) {
        return switch (v) {
            case "a" -> "";
            case "aa" -> "ா";
            case "i" -> "ி";
            case "ee", "ea" -> "ீ";
            case "u" -> "ு";
            case "oo" -> "ூ";
            case "e" -> "ெ";
            case "ai" -> "ை";
            case "o" -> "ொ";
            case "au", "ou" -> "ௌ";
            default -> "";
        };
    }
}
