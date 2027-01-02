package com.mrboora.plate.data

/**
 * A small offline list of everyday foods so the app is useful without a connection.
 * Values are approximate, per 100 g, rounded from typical published nutrition data.
 */
object FoodCatalog {
    private fun f(name: String, kcal: Int, p: Float, c: Float, fat: Float, serving: Float, label: String, micros: String = "") =
        FoodItem(name, "", kcal.toFloat(), p, c, fat, serving, label, origin = Sources.PLATE, micros = Micro.decode(micros))

    /**
     * An everyday food with a Health Canada twin (nutrition thread's list, Dec 10): the Canadian
     * Nutrient File's numbers per 100 g, with Plate's everyday serving where CNF's is odd (a spear
     * of broccoli, a whole 14" pizza). Named in the comment beside each.
     */
    private fun hc(name: String, kcal: Float, p: Float, c: Float, fat: Float, serving: Float, label: String, micros: String = "") =
        FoodItem(name, "", kcal, p, c, fat, serving, label, origin = Sources.HEALTH_CANADA, countries = setOf(Country.CA),
            // The twin's vitamins and minerals per 100 g (2.16.8 test: everyday foods showed "no info").
            micros = Micro.decode(micros))

    val foods: List<FoodItem> = listOf(
        hc("Apple", 52f, 0.3f, 13.8f, 0.2f, 180f, "1 medium", "calcium=6;fibre=1.9;folate=3;iron=0.12;magnesium=5;potassium=107;satfat=0.028;sodium=1;sugars=10.39;vitA=3;vitB12=0;vitB6=0.041;vitC=4.6;vitD=0;vitE=0.18;vitK=2.2;zinc=0.04"), // Apple, raw, with skin
        hc("Banana", 89f, 1.1f, 22.8f, 0.3f, 120f, "1 medium", "calcium=5;fibre=1.74;folate=20;iron=0.26;magnesium=27;potassium=358;satfat=0.112;sodium=1;sugars=12.23;vitA=3;vitB12=0;vitB6=0.367;vitC=8.7;vitD=0;vitE=0.1;vitK=0.5;zinc=0.15"), // Banana, raw
        hc("Orange", 47f, 0.9f, 11.8f, 0.1f, 130f, "1 medium", "calcium=40;fibre=1.79;folate=30;iron=0.1;magnesium=10;potassium=181;satfat=0.015;sodium=0;sugars=9.35;vitA=11;vitB12=0;vitB6=0.06;vitC=53.2;vitD=0;vitE=0.18;vitK=0;zinc=0.07"), // Orange, all commercial varieties, raw
        hc("Grapes", 69f, 0.7f, 18.1f, 0.2f, 100f, "1 cup", "calcium=10;fibre=1.2;folate=2;iron=0.36;magnesium=7;potassium=191;satfat=0.054;sodium=2;sugars=15.48;vitA=3;vitB12=0;vitB6=0.086;vitC=3.2;vitD=0;vitE=0.19;vitK=14.6;zinc=0.07"), // Grape, red or green (European type, such as Thompson seedless), adherent skin, raw
        hc("Strawberries", 33f, 0.7f, 7.7f, 0.3f, 150f, "1 cup", "calcium=16;fibre=2.24;folate=24;iron=0.41;magnesium=13;potassium=153;satfat=0.015;sodium=1;sugars=4.89;vitA=1;vitB12=0;vitB6=0.047;vitC=58.8;vitD=0;vitE=0.29;vitK=2.2;zinc=0.14"), // Strawberry, raw
        hc("Mango", 60f, 0.8f, 15f, 0.4f, 165f, "1 cup sliced", "calcium=11;fibre=1.6;folate=43;iron=0.16;magnesium=10;potassium=168;satfat=0.092;sodium=1;sugars=13.66;vitA=54;vitB12=0;vitB6=0.119;vitC=36.4;vitD=0;vitE=0.9;vitK=4.2;zinc=0.09"), // Mango, raw
        hc("Avocado", 160f, 2f, 8.5f, 14.7f, 150f, "1 fruit", "calcium=12;fibre=6.7;folate=81;iron=0.55;magnesium=29;potassium=485;satfat=2.126;sodium=7;sugars=0.66;vitA=7;vitB12=0;vitB6=0.257;vitC=10;vitD=0;vitE=2.07;vitK=21;zinc=0.64"), // Avocado, raw, all commercial varieties
        hc("Egg, boiled", 141f, 11.8f, 1.9f, 10f, 50f, "1 large", "calcium=44.82;fibre=0;folate=54.2;iron=1.387;magnesium=8.702;potassium=113.7;satfat=3.043;sodium=125.5;sugars=0.77;vitA=191.2;vitB12=1.616;vitB6=0.068;vitC=0;vitD=1.439;vitE=2.447;vitK=0.3;zinc=1.159"), // Egg, chicken, whole, cooked, boiled in shell, hard-cooked
        hc("Egg, fried", 193f, 12.9f, 1.1f, 14.8f, 46f, "1 large", "calcium=49.09;fibre=0;folate=59.12;iron=1.153;magnesium=9.537;potassium=124.8;satfat=4.008;sodium=329.1;sugars=0.839;vitA=248.2;vitB12=1.765;vitB6=0.075;vitC=0.005;vitD=2.213;vitE=3.417;vitK=4.786;zinc=1.263"), // Egg, chicken, whole, cooked, fried
        hc("Chicken breast, cooked", 165f, 31f, 0f, 3.6f, 120f, "1 piece", "calcium=15;fibre=0;folate=4;iron=1.04;magnesium=29;potassium=256;satfat=1.01;sodium=74;sugars=0;vitA=6;vitB12=0.34;vitB6=0.6;vitC=0;vitD=0.1;vitE=0.27;zinc=1"), // Chicken, broiler, breast, meat, roasted
        f("Chicken curry", 150, 13f, 5f, 9f, 250f, "1 bowl", "calcium=36.6;fibre=0.824;folate=12.5;iron=0.917;magnesium=25.9;potassium=298;satfat=1.62;sodium=327;sugars=2.28;vitA=30.2;vitB12=0.306;vitB6=0.37;vitC=6.7;vitD=0.072;vitE=0.799;zinc=1.29"),
        hc("Salmon, cooked", 206f, 22.1f, 0f, 12.3f, 125f, "1 fillet", "calcium=15;fibre=0;folate=34;iron=0.34;magnesium=30;potassium=384;satfat=2.397;sodium=61;sugars=0;vitA=69;vitB12=2.8;vitB6=0.647;vitC=3.7;vitD=6.8;vitE=1.14;vitK=0.1;zinc=0.43"), // Fish, salmon, atlantic, farmed, baked or broiled
        hc("Tuna, canned in water", 116f, 25.5f, 0f, 0.8f, 85f, "1 can drained", "calcium=11;fibre=0;folate=4;iron=1.53;magnesium=27;potassium=237;satfat=0.23;sodium=50;sugars=0;vitA=0;vitB12=2.99;vitB6=0.35;vitC=0;vitD=1.21;vitE=0.33;zinc=0.77"), // Fish, tuna, light, canned in water, drained, unsalted
        hc("Beef, lean ground, cooked", 250f, 25.9f, 0f, 15.4f, 100f, "1 portion", "calcium=18;fibre=0;folate=9;iron=2.6;magnesium=21;potassium=318;satfat=5.895;sodium=72;sugars=0;vitA=3;vitB12=2.64;vitB6=0.382;vitC=0;vitD=0;vitE=0.12;vitK=1.2;zinc=6.31"), // Beef, ground, lean, broiled
        hc("Tofu, firm", 78f, 9f, 2.9f, 4.2f, 100f, "1/4 block", "calcium=140;fibre=0.9;folate=19;iron=1.61;magnesium=37;potassium=148;satfat=0.793;sodium=12;sugars=0.6;vitA=0;vitB12=0;vitB6=0.071;vitC=0.2;vitD=0;vitE=0.01;zinc=0.83"), // Tofu, regular, firm or extra firm (prepared with magnesium chloride and calcium sulphate or calcium chloride)
        // Vitamins and minerals: UK CoFID 2021, 12-495 (nutrition, Dec 28). The licence asks for a line: [Sources.credit].
        // D, K, B6 and B12 weren't measured, so they stay unknown.
        // Estimates (nutrition, Jan 2): soya from Nutrela's label on Open Food Facts (8906032018919); ragi grain from IFCT 2017, quoted on nnwa.in.
        f("Soya chunks, dry", 354, 53.2f, 33.5f, 0.8f, 30f, "1 handful", "sodium=8;sugars=7.2").copy(estimated = "k"),
        f("Ragi flour", 321, 7.2f, 66.8f, 1.9f, 30f, "1 serving", "calcium=364;fibre=11.2;iron=4.6").copy(estimated = "k"),
        f("Paneer", 296, 18f, 6f, 22f, 50f, "5 cubes", "calcium=480;fibre=0;folate=25;iron=0;magnesium=23;potassium=69;satfat=14.4;sodium=24;sugars=0.9;vitA=254;vitC=0;vitE=0.41;zinc=3.2"),
        f("Dal (lentil curry)", 116, 7f, 15f, 3f, 200f, "1 bowl", "calcium=25.4;fibre=4.93;folate=118;iron=1.83;magnesium=34.8;potassium=307;satfat=1.28;sodium=236;vitB12=0;vitB6=0.106;vitC=4.11;vitD=0;zinc=0.824"),
        f("Chana masala", 140, 6f, 18f, 5f, 200f, "1 bowl", "calcium=34.6;fibre=3.3;folate=104;iron=1.99;magnesium=32;potassium=246;satfat=0.58;sodium=239;sugars=4;vitA=10.6;vitB12=0;vitB6=0.121;vitC=6.28;vitD=0;vitE=0.754;zinc=0.957"),
        f("Rajma (kidney bean curry)", 125, 6f, 16f, 4f, 200f, "1 bowl", "calcium=47.7;fibre=6.49;folate=51.4;iron=2.19;magnesium=34.4;potassium=341;satfat=0.377;sodium=238;vitA=10;vitB12=0;vitB6=0.107;vitC=6.28;vitD=0;vitE=0.505;zinc=0.615"),
        hc("Roti / chapati", 303f, 9.9f, 48f, 7.9f, 40f, "1 roti", "calcium=62.49;fibre=8.092;folate=56.14;iron=2.737;magnesium=77.9;potassium=341;satfat=2.75;sodium=462.7;sugars=3.86;vitA=24;vitB12=0;vitB6=0.09725;vitC=0;vitD=0;vitE=0.55;vitK=3.3;zinc=2.339"), // Indian, bread, chapati or roti, whole wheat
        hc("Naan", 289f, 8.9f, 50f, 5.9f, 90f, "1 piece", "calcium=73.14;fibre=2.788;folate=116.4;iron=3.115;magnesium=20.33;potassium=111.1;satfat=1.186;sodium=730;sugars=4.705;vitA=0;vitB12=0;vitB6=0.04181;vitC=0.006527;vitD=0;vitE=0.79;vitK=0.229;zinc=0.9106"), // Indian, bread, naan
        hc("Basmati rice, cooked", 130f, 2.7f, 28.2f, 0.3f, 160f, "1 cup", "calcium=10;fibre=0.42;folate=3;iron=0.2;magnesium=12;potassium=35;satfat=0.077;sodium=1;sugars=0.05;vitA=0;vitB12=0;vitB6=0.093;vitC=0;vitD=0;vitE=0.04;vitK=0;zinc=0.49"), // Grains, rice, white, long-grain, regular, cooked
        hc("Brown rice, cooked", 123f, 2.7f, 25.6f, 1f, 160f, "1 cup", "calcium=3;fibre=1.48;folate=9;iron=0.56;magnesium=39;potassium=86;satfat=0.26;sodium=4;sugars=0.24;vitA=0;vitB12=0;vitB6=0.123;vitC=0;vitD=0;vitE=0.17;vitK=0.2;zinc=0.71"), // Grains, rice, brown, long-grain, cooked
        f("Jeera rice", 160, 3f, 27f, 4.5f, 160f, "1 cup", "calcium=17.2;fibre=0.424;folate=2.49;iron=0.792;magnesium=11.7;potassium=54.5;satfat=1.9;sodium=239;sugars=0.06;vitB12=0;vitB6=0.062;vitC=0.059;vitD=0;zinc=0.424"),
        f("Biryani, chicken", 180, 9f, 22f, 6f, 300f, "1 plate", "calcium=29.9;fibre=0.594;folate=8.16;iron=0.607;magnesium=19.7;potassium=180;satfat=1.11;sodium=243;sugars=1.29;vitA=12.3;vitB12=0.171;vitB6=0.234;vitC=3.03;vitD=0.038;vitE=0.471;zinc=0.961"),
        f("Idli", 132, 4f, 28f, 0.4f, 40f, "1 piece", "calcium=21.5;fibre=2.1;folate=12.7;iron=0.976;magnesium=33.5;potassium=130;satfat=0.063;sodium=187;vitA=0.1;vitB12=0;vitB6=0.072;vitC=0;vitD=0;vitE=0.074;zinc=0.629"),
        f("Dosa, plain", 168, 3.9f, 29f, 3.7f, 80f, "1 dosa", "calcium=21.7;fibre=2.06;folate=12.5;iron=0.969;magnesium=33.2;potassium=129;satfat=0.441;sodium=181;vitA=0.097;vitB12=0;vitB6=0.075;vitC=0;vitD=0;vitE=0.401;zinc=0.643"),
        hc("Samosa", 301f, 5.3f, 30.4f, 17.9f, 60f, "1 piece", "calcium=32.66;fibre=1.919;folate=66.78;iron=1.894;magnesium=19.35;potassium=176.2;satfat=5.703;sodium=794.1;vitA=40.47;vitB12=0.064;vitB6=0.113;vitC=2.998;vitD=0.314;zinc=0.542"), // Indian, samosa, vegetarian
        f("Poha", 130, 2.5f, 23f, 3f, 200f, "1 bowl", "calcium=11.3;fibre=1.97;folate=15.8;iron=0.477;magnesium=20.8;potassium=100;satfat=0.689;sodium=141;sugars=1.65;vitA=6.52;vitB12=0;vitB6=0.14;vitC=6.42;vitD=0;vitE=0.497;zinc=0.497"),
        hc("Pasta, cooked", 158f, 5.8f, 30.9f, 0.9f, 140f, "1 cup", "calcium=7;fibre=1.8;folate=119.2;iron=1.28;magnesium=18;potassium=44;satfat=0.176;sodium=1;sugars=0.56;vitA=0;vitB12=0;vitB6=0.049;vitC=0;vitD=0;vitE=0.06;vitK=0;zinc=0.51"), // Pasta (macaroni, spaghetti), enriched, cooked
        hc("Bread, whole wheat", 257f, 10.7f, 45.6f, 3f, 32f, "1 slice", "calcium=73;fibre=6.28;folate=31;iron=2.42;magnesium=76;potassium=205;satfat=0.785;sodium=593;sugars=3.24;vitA=0;vitB12=0;vitB6=0.137;vitC=0;vitD=0.33;vitE=2.66;vitK=7.8;zinc=1.66"), // Bread, whole wheat, commercial
        hc("Bread, white", 261f, 9.1f, 49.2f, 2.7f, 28f, "1 slice", "calcium=79;fibre=3.32;folate=177.9;iron=3.63;magnesium=39;potassium=110;satfat=0.641;sodium=513;sugars=7.62;vitA=0;vitB12=0.043;vitB6=0.049;vitC=0;vitD=0.33;vitE=0.152;vitK=0.2;zinc=0.86"), // Bread, white, commercial
        hc("Oats, dry", 388f, 13.3f, 66.7f, 7.2f, 40f, "1/2 cup", "calcium=52;fibre=9.3;folate=49;iron=3.8;magnesium=135;potassium=383;satfat=1.337;sodium=3;sugars=1;vitB12=0;vitB6=0.1;vitC=0;vitD=0;zinc=3.073"), // Cereal, hot, oats (oatmeal), quick, dry, Quaker
        hc("Potato, boiled", 86f, 2f, 19.9f, 0.1f, 150f, "1 medium", "calcium=8.733;fibre=1.64;folate=9.973;iron=0.848;magnesium=22.73;potassium=381.3;satfat=0.02603;sodium=4.933;sugars=0.87;vitA=0;vitB12=0;vitB6=0.2937;vitC=12.29;vitD=0;vitE=0.01;zinc=0.3131"), // Potato, boiled, flesh and skin
        hc("Sweet potato, baked", 90f, 2f, 20.7f, 0.1f, 130f, "1 medium", "calcium=38;fibre=3.3;folate=6;iron=0.69;magnesium=27;potassium=475;satfat=0.052;sodium=36;sugars=6.48;vitA=961;vitB12=0;vitB6=0.286;vitC=19.6;vitD=0;vitE=0.71;vitK=2.3;zinc=0.32"), // Sweet potato, baked, skin removed after baking
        hc("Broccoli", 34f, 2.8f, 6.6f, 0.4f, 90f, "1 cup", "calcium=47;fibre=2.4;folate=63;iron=0.73;magnesium=21;potassium=316;satfat=0.114;sodium=33;sugars=1.7;vitA=31;vitB12=0;vitB6=0.175;vitC=89.2;vitD=0;vitE=0.78;vitK=101.6;zinc=0.41"), // Broccoli, raw
        hc("Spinach", 23f, 2.9f, 3.6f, 0.4f, 30f, "1 cup raw", "calcium=99;fibre=2.2;folate=194;iron=2.71;magnesium=79;potassium=558;satfat=0.063;sodium=79;sugars=0.42;vitA=469;vitB12=0;vitB6=0.195;vitC=28.1;vitD=0;vitE=2.03;vitK=482.9;zinc=0.53"), // Spinach, raw
        f("Mixed salad", 20, 1.3f, 3.5f, 0.2f, 100f, "1 bowl", "calcium=14.1;fibre=1.07;folate=11.3;iron=0.247;magnesium=10.2;potassium=161;satfat=0.031;sodium=150;sugars=2.33;vitA=15.7;vitB12=0;vitB6=0.066;vitC=8.9;vitD=0;vitE=0.199;vitK=8.15;zinc=0.158"),
        hc("Milk, 2%", 47f, 3.3f, 4.4f, 1.8f, 257.8f, "1 cup (250 ml)", "calcium=120;fibre=0;folate=5;iron=0.15;magnesium=11.4;potassium=163;satfat=1.221;sodium=54.2;sugars=4.24;vitA=63.16;vitB12=0.53;vitB6=0.034;vitC=0.2;vitD=1.939;vitE=0.03;vitK=0.2;zinc=0.347"), // Milk, fluid, partly skimmed, 2% M.F.
        hc("Greek yogurt, plain 2%", 69f, 9.7f, 4f, 2f, 170f, "1 tub", "calcium=282.9;fibre=0;folate=0;iron=0;magnesium=14.29;potassium=160;satfat=1.143;sodium=51;sugars=3.429;vitA=11.43;vitB12=0.343;vitB6=0.0411;vitC=0.686;vitD=0.857;zinc=0"), // Yogourt (yogurt), Greek style, 2% M.F., plain
        hc("Curd / dahi", 50f, 4.6f, 3.4f, 2f, 150f, "1 bowl", "calcium=147;fibre=0;folate=5;iron=0.12;magnesium=11;potassium=174;satfat=1.307;sodium=40;sugars=3.45;vitA=14;vitB12=0.24;vitB6=0.032;vitC=0.5;vitD=0;vitE=0.06;vitK=0.2;zinc=0.52"), // Yogourt (yogurt), 2-3.9% M.F., plain
        hc("Cheddar cheese", 412f, 23.3f, 6.5f, 32.6f, 28f, "1 slice", "calcium=956;fibre=0;folate=10;iron=1.54;magnesium=37;potassium=109;satfat=19.99;sodium=980;sugars=0.14;vitA=337.1;vitB12=1.57;vitB6=0.039;vitC=0;vitD=0.2;vitE=0.71;zinc=4.58"), // Cheese, cheddar, medium
        hc("Butter", 717f, 0.8f, 0.1f, 81.1f, 10f, "1 tbsp", "calcium=24;fibre=0;folate=3;iron=0.02;magnesium=2;potassium=24;satfat=51.37;sodium=643;sugars=0.06;vitA=684;vitB12=0.17;vitB6=0.003;vitC=0;vitD=0.593;vitE=2.32;vitK=7;zinc=0.09"), // Butter, regular
        hc("Ghee", 900f, 0f, 0f, 100f, 5f, "1 tsp", "calcium=0;fibre=0;iron=0;satfat=60;sodium=0;sugars=0;vitC=0"), // Butter, Clarified butter (ghee)
        hc("Olive oil", 885f, 0f, 0f, 100f, 14f, "1 tbsp", "calcium=1;fibre=0;folate=0;iron=0.56;magnesium=0;potassium=1;satfat=13.81;sodium=2;sugars=0;vitA=0;vitB12=0;vitB6=0;vitC=0;vitD=0;vitE=14.35;vitK=60.2;zinc=0"), // Vegetable oil, olive
        hc("Peanut butter", 589f, 22.2f, 22.3f, 51.4f, 32f, "2 tbsp", "calcium=49;fibre=5.6;folate=87;iron=1.74;magnesium=168;potassium=558;satfat=10.32;sodium=17;sugars=10.49;vitA=0;vitB12=0;vitB6=0.441;vitC=0;vitD=0;vitE=9.1;vitK=0.3;zinc=2.51"), // Peanut butter, smooth type, fat and sugar added
        hc("Almonds", 579f, 21.1f, 21.6f, 49.9f, 28f, "1 handful", "calcium=269;fibre=12.5;folate=44;iron=3.71;magnesium=270;potassium=733;satfat=3.802;sodium=1;sugars=4.35;vitA=0;vitB12=0;vitB6=0.137;vitC=0;vitD=0;vitE=25.63;vitK=0;zinc=3.12"), // Nuts, almonds, dried, unblanched, unroasted
        hc("Dark chocolate 70%", 599f, 7.8f, 45.9f, 42.6f, 20f, "2 squares", "calcium=73;fibre=10.9;iron=11.9;magnesium=228;potassium=715;satfat=24.48;sodium=20;sugars=23.99;vitA=2;vitB12=0.28;vitB6=0.03;vitD=0;vitE=0.59;vitK=7.3;zinc=3.31"), // Candies, chocolate, dark, 70-85% cocoa solids
        hc("Pizza, cheese", 266f, 11.4f, 33.3f, 9.7f, 107f, "1 slice", "calcium=188;fibre=2.3;folate=128.4;iron=2.48;magnesium=24;potassium=172;satfat=4.465;sodium=598;sugars=3.58;vitA=69;vitB12=0.42;vitB6=0.08;vitC=1.4;vitD=0;vitE=0.83;vitK=6.7;zinc=1.34"), // Fast foods, pizza, cheese, regular crust
        hc("Burger, beef", 263f, 13.3f, 29.6f, 10.2f, 220f, "1 burger", "calcium=116;fibre=1.8;folate=66.3;iron=2.87;magnesium=22;potassium=197;satfat=3.567;sodium=487;sugars=5.95;vitA=3;vitB12=1.2;vitB6=0.108;vitC=0.3;vitD=0.05;vitE=0.07;zinc=2.03"), // Fast foods, sandwiches and burgers, hamburger, regular, single patty, with condiments
        hc("French fries", 312f, 3.4f, 41.4f, 14.7f, 117f, "1 medium", "calcium=18;fibre=3.8;folate=30;iron=0.81;magnesium=35;potassium=579;satfat=2.336;sodium=210;sugars=0.3;vitA=0;vitB12=0;vitB6=0.372;vitC=4.7;vitD=0;vitE=1.67;vitK=11.2;zinc=0.5"), // Fast foods, side dish, potato, french-fried in vegetable oil
        hc("Coffee, black", 1f, 0.1f, 0f, 0f, 250.2f, "1 cup (250 ml)", "calcium=2;fibre=0;folate=2;iron=0.01;magnesium=3;potassium=49;satfat=0.002;sodium=2;sugars=0;vitA=0;vitB12=0;vitB6=0.001;vitC=0;vitD=0;vitE=0.01;vitK=0.1;zinc=0.02"), // Coffee, brewed, prepared with tap water
        f("Chai with milk & sugar", 60, 1.6f, 9f, 1.8f, 150f, "1 small cup (150 ml)", "calcium=61.8;fibre=0;folate=5.43;iron=0.103;magnesium=7.87;potassium=110;satfat=1.1;sodium=23;sugars=9;vitB12=0.242;vitB6=0.016;vitC=0;vitE=0.038;vitK=0.161;zinc=0.202"),
        hc("Orange juice", 49f, 0.7f, 11.5f, 0.1f, 263.1f, "1 glass (250 ml)", "calcium=11;fibre=0.3;folate=19;iron=0.13;magnesium=11;potassium=178;satfat=0.014;sodium=2;sugars=8.31;vitA=2;vitB12=0;vitB6=0.076;vitC=33.6;vitD=0;vitE=0.2;vitK=0;zinc=0.07"), // Orange juice, chilled, includes from concentrate
        hc("Cola", 42f, 0f, 10.4f, 0.2f, 355f, "1 can (355 ml)", "calcium=1;fibre=0;folate=0;iron=0.02;magnesium=0;potassium=5;satfat=0;sodium=3;sugars=9.94;vitA=0;vitB12=0;vitB6=0;vitC=0;vitD=0;vitE=0;vitK=0;zinc=0.09"), // Carbonated drinks, cola
        hc("Beer", 43f, 0.5f, 3.5f, 0f, 355f, "1 can (355 ml)", "calcium=4;fibre=0;folate=6;iron=0.02;magnesium=6;potassium=27;satfat=0;sodium=4;sugars=0;vitA=0;vitB12=0.02;vitB6=0.046;vitC=0;vitD=0;vitE=0;vitK=0;zinc=0.01"), // Alcohol, beer, regular, (5% alcohol by volume)
        hc("Protein shake (whey + water)", 359f, 58.1f, 29.1f, 1.2f, 28.7f, "1 scoop of powder", "calcium=698;fibre=0;folate=395;iron=1.26;magnesium=233;potassium=872;satfat=0.581;sodium=372;sugars=1.16;vitA=872;vitB12=3.49;vitB6=1.163;vitC=34.9;vitD=0;vitE=7.85;vitK=46.5;zinc=8.72"), // Beverage, whey protein isolate, powder
    )

    fun search(q: String): List<FoodItem> {
        val terms = q.trim().lowercase().split(" ").filter { it.isNotBlank() }
        if (terms.isEmpty()) return emptyList()
        return foods.map { it to Spelling.matched(it.name.lowercase(), terms) }
            .filter { (_, score) -> Spelling.enough(score, terms.size) }
            .sortedByDescending { it.second }.map { it.first }
    }
}
