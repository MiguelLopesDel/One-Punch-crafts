package com.onepunchcrafts.runtime.balance;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.Technique;
import com.onepunchcrafts.api.ability.Ability;
import com.onepunchcrafts.api.ability.AbilityContext;
import com.onepunchcrafts.api.ability.AttackPlan;
import com.onepunchcrafts.api.ability.Timeline;
import com.onepunchcrafts.content.ConsecutiveNormalPunches;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.runtime.PowerRegistries;
import com.onepunchcrafts.runtime.combat.BorosDamageRules;
import com.onepunchcrafts.runtime.combat.BorosMitigationInterceptor;
import com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules;
import com.onepunchcrafts.runtime.combat.BorosNpcRules;
import com.onepunchcrafts.runtime.combat.BorosRegeneration;
import com.onepunchcrafts.runtime.combat.BorosThrowRules;
import com.onepunchcrafts.runtime.combat.GarouMonsterizationRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The balance sheet: every character's forms (health, defense, strength, regeneration) and every
 * attack (damage per hit, hits per use), computed from the code itself, never copied. Timeline-driven
 * techniques are read from their timelines; damage dealt by code (wells, blasts, Boros) is declared here
 * from the same constants the game uses. tools/balance-sheet renders it as a page; BalanceSheetTest
 * fails when the page is out of date or a registered strike is missing from it.
 */
public final class BalanceSheet {
    private BalanceSheet() {}

    /**
     * A form a character fights in. `taken` is the share of a blow that lands (Boros), `resistance` the
     * share taken off (Garou); `capShare` caps one blow as a share of health; `seriousShare` > 0 means a
     * Serious blow takes that fixed share instead of killing outright. `reserve` is life beyond the body
     * that ordinary blows must also burn through (Boros' energy, which regrows him).
     */
    public record Form(String character, String id, String name, double health, double strength,
                       double taken, double resistance, double capShare, double seriousShare,
                       boolean immune, double refillSeconds, String regen, double reserve) {}

    /**
     * One way an attack lands. `perHit` is the damage of one hit before the attacker's form strength
     * (when `scales`) and before the defender's defense; `forms` limits which attacker forms can use it.
     */
    public record Attack(String character, String technique, String input, String strike, String tier,
                         double perHit, int hits, boolean scales, List<String> forms, String note) {}

    public record Sheet(List<Form> forms, List<Attack> attacks) {}

    private static final List<String> GAROU_FORMS = List.of("garou:0", "garou:1", "garou:2", "garou:3", "garou:4",
            "garou:cosmic", "garou:cosmic_saitama");
    private static final List<String> COSMIC = List.of("garou:cosmic", "garou:cosmic_saitama");

    public static Sheet build(PowerRegistries registries) {
        List<Form> forms = new ArrayList<>();
        forms.add(new Form("saitama", "saitama", "Saitama", 0, 1, 0, 0, 0, 0, true, 0, "imune a todo dano", 0));
        String[] boros = {"Armadurado", "Liberado", "Explosão Meteórica"};
        for (int form = 0; form < 3; form++) {
            double refill = BorosDamageRules.npcRegenDivisor(form) / 20.0;
            forms.add(new Form("boros", "boros:" + form, "Boros " + boros[form], BorosMitigationInterceptor.MAX_HEALTH,
                    BorosDamageRules.playerFormScale(form), BorosDamageRules.taken(form), 0, BorosDamageRules.MAX_SHARE_PER_HIT,
                    0, false, refill, "vida cheia em " + fmt(refill) + " s, pagando " + fmt(BorosRegeneration.ENERGY_PER_HEALTH)
                    + " de energia por ponto. Despedaçado, se reconstrói em 1 s se a energia pagar; só morre de vez com golpe Sério, "
                    + "Canhão Rugidor Explosão Estelar ou sem energia. Energia cheia: " + fmt(BorosRegeneration.rebuilds(BorosNpcRules.ENERGY,
                    BorosMitigationInterceptor.MAX_HEALTH)) + " corpos inteiros",
                    BorosRegeneration.reserve(BorosNpcRules.ENERGY)));
        }
        String[] stages = {"Humano", "Transformação parcial", "Carapaça", "Mutação alada", "Quatro braços"};
        for (int stage = 0; stage <= 4; stage++) {
            double per = GarouMonsterizationRules.regeneration(stage, false, false);
            forms.add(new Form("garou", "garou:" + stage, "Garou " + stages[stage], GarouMonsterizationRules.health(stage),
                    GarouMonsterizationRules.formStrength(stage, false, false), 1, GarouMonsterizationRules.resistance(stage), 0, 0,
                    false, per > 0 ? 1 / per : 0, per > 0 ? "vida cheia em " + fmt(1 / per) + " s fora de combate, metade em combate"
                    : "só pela fome (cura vanilla × vida/20)", 0));
        }
        double cosmicRefill = GarouMonsterizationRules.COSMIC_REFILL_SECONDS;
        for (boolean saitamaMode : new boolean[]{false, true})
            forms.add(new Form("garou", saitamaMode ? "garou:cosmic_saitama" : "garou:cosmic",
                    saitamaMode ? "Garou Cósmico (modo Saitama)" : "Garou Cósmico", GarouMonsterizationRules.COSMIC_HEALTH,
                    GarouMonsterizationRules.formStrength(4, true, saitamaMode), 1, GarouMonsterizationRules.COSMIC_RESISTANCE, 0,
                    1.0 / GarouMonsterizationRules.SERIOUS_HITS_TO_FELL_COSMIC, false, cosmicRefill,
                    "vida cheia em " + fmt(cosmicRefill) + " s fora de combate, nada em combate", 0));

        List<Attack> attacks = new ArrayList<>();
        timelineAttacks(registries, SaitamaContent.POWER_SET, "saitama", attacks);
        timelineAttacks(registries, GarouContent.POWER_SET, "garou", attacks);
        garouCodeAttacks(registries, attacks);
        attacks.add(strike(registries, "saitama", "skill.saitama.serious_table_flip", "Z", SaitamaContent.TABLE_FLIP_STRIKE, 1, null,
                "por pedaço do chão que atravessa o alvo, no máximo um a cada meio segundo"));
        borosAttacks(attacks);
        return new Sheet(forms, attacks);
    }

    // ---------------------------------------------------------------- read from timelines

    private static final AbilityContext CONTEXT = new AbilityContext("balance", 0, Optional.empty(), List.of(),
            new Id("onepunchcrafts", "balance"), Map.of());
    /** Area techniques strike each target they captured: read with one target, so the row is per target. */
    private static final AbilityContext ONE_TARGET = new AbilityContext("balance", 0, Optional.empty(), List.of("target"),
            new Id("onepunchcrafts", "balance"), Map.of());

    private static void timelineAttacks(PowerRegistries registries, Id powerSet, String character, List<Attack> out) {
        for (var page : registries.powerSets.require(powerSet).techniquePages())
            for (Id techniqueId : page.techniques()) {
                Technique technique = registries.techniques.require(techniqueId);
                String name = technique.presentation().nameKey();
                List<String> forms = character.equals("garou") ? garouForms(techniqueId) : null;
                technique.primaryAbility().ifPresent(primary -> registries.abilities.require(primary).primaryAttack(CONTEXT)
                        .ifPresent(plan -> {
                            for (AttackPlan.Action action : plan.actions()) {
                                if (action instanceof AttackPlan.Action.Strike strike)
                                    add(registries, out, character, name, "clique", Map.of(strike.strikeId(), 1), forms);
                                if (action instanceof AttackPlan.Action.StartTimeline timeline)
                                    add(registries, out, character, name, "clique", strikes(timeline.timeline()), forms);
                            }
                        }));
                if (technique.activeAction() instanceof Technique.ActiveAction.Cast cast) {
                    Ability ability = registries.abilities.require(cast.ability());
                    Map<Id, Integer> strikes = scheduledStrikes(ability.activate(CONTEXT));
                    if (strikes.isEmpty()) add(registries, out, character, name, "Z (por alvo)",
                            scheduledStrikes(ability.activate(ONE_TARGET)), forms);
                    else add(registries, out, character, name, "Z", strikes, forms);
                }
            }
    }

    private static List<String> garouForms(Id technique) {
        if (technique.equals(GarouContent.COPIED_SERIOUS_PUNCH)) return List.of("garou:cosmic_saitama");
        return GarouContent.COSMIC_TECHNIQUES.contains(technique) ? COSMIC : null;
    }

    private static Map<Id, Integer> scheduledStrikes(Ability.Activation activation) {
        return activation instanceof Ability.Activation.Scheduled scheduled ? strikes(scheduled.timeline()) : Map.of();
    }

    private static Map<Id, Integer> strikes(Timeline timeline) {
        Map<Id, Integer> counts = new LinkedHashMap<>();
        for (Timeline.Step step : timeline.steps()) {
            Timeline.Command command = step.command();
            Id id = null;
            if (command instanceof Timeline.Command.StrikeTarget c) id = c.strikeId();
            else if (command instanceof Timeline.Command.StrikeCone c) id = c.strikeId();
            else if (command instanceof Timeline.Command.StrikeSweep c) id = c.strikeId();
            else if (command instanceof Timeline.Command.StrikeCylinder c) id = c.strikeId();
            else if (command instanceof Timeline.Command.StrikeArea c) id = c.strikeId();
            if (id != null) counts.merge(id, 1, Integer::sum);
        }
        return counts;
    }

    private static void add(PowerRegistries registries, List<Attack> out, String character, String technique, String input,
                            Map<Id, Integer> strikes, List<String> forms) {
        strikes.forEach((id, hits) -> {
            // A click that strikes and also starts a timeline striking the same way is one blow, not two.
            Attack attack = strike(registries, character, technique, input, id, hits, forms, "");
            if (!out.contains(attack)) out.add(attack);
        });
    }

    private static Attack strike(PowerRegistries registries, String character, String technique, String input, Id id,
                                 int hits, List<String> forms, String note) {
        var damage = registries.strikes.require(id).damage();
        boolean serious = damage.tier() == com.onepunchcrafts.api.combat.DamageTier.SERIOUS;
        return new Attack(character, technique, input, id.toString(), damage.tier().name(), damage.amount(), hits,
                character.equals("garou") && !serious, forms, note);
    }

    // ---------------------------------------------------------------- dealt by code

    private static void garouCodeAttacks(PowerRegistries r, List<Attack> out) {
        String water = "technique.garou.flowing_water";
        out.add(strike(r, "garou", water, "clique (3º golpe)", GarouContent.CROSS_STRIKE, 1, null, "finalizador da sequência jab, jab, cross"));
        out.add(strike(r, "garou", water, "clique (3º, segurando S)", GarouContent.SIDE_KICK_STRIKE, 1, null, "finalizador: chute lateral"));
        out.add(strike(r, "garou", water, "clique (3º, segurando espaço)", GarouContent.UPPERCUT_STRIKE, 1, null, "finalizador: uppercut"));
        out.add(strike(r, "garou", "key.onepunchcrafts.garou_heavy_attack", "B", GarouContent.HEAVY_STRIKE, 1, null, "soco pesado"));
        out.add(strike(r, "garou", water, "clique (mãos extras)", GarouContent.MONSTER_ARM_STRIKE, 2, List.of("garou:4"),
                "quatro braços: duas mãos a mais por soco básico que acerta"));
        String gravity = "technique.garou.gravity_knuckle";
        int crushes = GarouContent.GRAVITY_WELL_LIFE / GarouContent.GRAVITY_CRUSH_INTERVAL;
        out.add(strike(r, "garou", gravity, "clique", GarouContent.GRAVITY_STRIKE, 1, COSMIC, "o soco em quem acertou"));
        out.add(strike(r, "garou", gravity, "clique", GarouContent.GRAVITY_CRUSH_STRIKE, crushes, COSMIC,
                "esmagamento da singularidade, para quem fica preso no núcleo os " + GarouContent.GRAVITY_WELL_LIFE / 20 + " s"));
        out.add(strike(r, "garou", gravity, "clique", GarouContent.GRAVITY_COLLAPSE_STRIKE, 1, COSMIC, "colapso no fim"));
        int blows = GarouContent.GRAVITY_BARRAGE_BLOWS;
        int barrageCrushes = blows * (1 + GarouContent.GRAVITY_BARRAGE_WELL_LIFE / GarouContent.GRAVITY_CRUSH_INTERVAL);
        out.add(strike(r, "garou", gravity, "Z", GarouContent.GRAVITY_CRUSH_STRIKE, barrageCrushes, COSMIC,
                blows + " golpes e o esmagamento de cada singularidade pequena, se o alvo ficar no núcleo de todas"));
        out.add(strike(r, "garou", gravity, "Z", GarouContent.GRAVITY_COLLAPSE_STRIKE, blows, COSMIC, "colapso de cada singularidade"));
        out.add(strike(r, "garou", "technique.garou.nuclear_fission", "clique ou Z", GarouContent.NUCLEAR_STRIKE, 1, COSMIC,
                "no centro da explosão; cai até zero na onda de choque"));
        int bursts = GarouContent.NUCLEAR_GRAVITY_BLOWS / 2;
        out.add(strike(r, "garou", "technique.garou.nuclear_gravity_knuckle", "Z", GarouContent.NUCLEAR_GRAVITY_BURST_STRIKE, bursts, COSMIC,
                "explosões engolidas, em quem está preso no núcleo"));
        Attack release = strike(r, "garou", "technique.garou.nuclear_gravity_knuckle", "Z", GarouContent.NUCLEAR_STRIKE, 1, COSMIC,
                "liberação: explosão nuclear +25% por explosão engolida; até ×2 a mais como finalizador de sequência");
        out.add(new Attack(release.character(), release.technique(), release.input(), release.strike(), release.tier(),
                release.perHit() * (1 + 0.25 * bursts), 1, true, COSMIC, release.note()));
        out.add(strike(r, "garou", "technique.garou.gamma_ray_burst", "Z", GarouContent.COSMIC_STRIKE, 1, COSMIC, "feixe de 48 blocos"));
    }

    private static void borosAttacks(List<Attack> out) {
        List<String> all = List.of("boros:0", "boros:1", "boros:2");
        String counter = "contra-ataque: ×" + fmt(BorosDamageRules.npcCounter(0)) + " armadurado, ×" + fmt(BorosDamageRules.npcCounter(1)) + " liberado";
        int punches = (BorosNpcGrappleRules.THROW - 1 - BorosNpcGrappleRules.FIRST_IMPACT) / BorosNpcGrappleRules.PUNCH_INTERVAL + 1;
        // The NPC's attack grows with his form (BorosNpcRules.attack sets his attack damage on every form change).
        for (int form = 0; form < 3; form++) {
            List<String> only = List.of("boros:" + form);
            double npc = BorosNpcRules.attack(form);
            out.add(boros("boros_npc", "Jab", npc * BorosDamageRules.NPC_JAB, 1, only, counter));
            out.add(boros("boros_npc", "Cross", npc * BorosDamageRules.NPC_CROSS, 1, only, counter));
            out.add(boros("boros_npc", "Chute", npc * BorosDamageRules.NPC_KICK, 1, only, counter));
            out.add(boros("boros_npc", "Rush", "golpes", npc * BorosDamageRules.NPC_JAB, BorosDamageRules.NPC_RUSH_CONTACTS - 1, only, counter));
            out.add(boros("boros_npc", "Rush", "chute final", npc * BorosDamageRules.NPC_KICK, 1, only, counter));
            if (form == 2) out.add(boros("boros_npc", "Joelhada aérea", npc * BorosDamageRules.NPC_KNEE, 1, only, "depois de três golpes num alvo no ar"));
            out.add(boros("boros_npc", "Rajada de energia", npc * BorosNpcRules.shotMultiplier(BorosNpcRules.Action.ENERGY_BLAST, form), 1, only, ""));
            out.add(boros("boros_npc", "Canhão no peito", npc * BorosNpcRules.shotMultiplier(BorosNpcRules.Action.CHEST_BEAM, form),
                    BorosDamageRules.NPC_CHEST_BEAM_CONTACTS, only, ""));
            out.add(boros("boros_npc", "Agarrão", "pegada", npc * BorosDamageRules.NPC_GRAB, 1, only, ""));
            out.add(boros("boros_npc", "Agarrão", "socos carregando", npc * BorosDamageRules.NPC_DRIVE_PUNCH, punches, only,
                    "um a cada " + BorosNpcGrappleRules.PUNCH_INTERVAL + " ticks por até 26 s"));
            out.add(boros("boros_npc", "Agarrão", "arremesso", BorosThrowRules.DAMAGE, 1, only, "dano fixo em qualquer forma"));
        }
        // He fires it in Meteoric Burst (casting switches him to it), with that form's attack.
        collapsingStar(out, "boros_npc", BorosNpcRules.attack(2), all, "último recurso; ");
        for (int form = 0; form < 3; form++) {
            List<String> only = List.of("boros:" + form);
            double attack = BorosDamageRules.PLAYER_ATTACK * BorosDamageRules.playerFormScale(form);
            out.add(boros("boros_player", "Soco", attack, 1, only, "ataque base × escala da forma"));
            out.add(boros("boros_player", "Projeção de energia", attack * BorosDamageRules.PLAYER_PROJECTION, 1, only, ""));
            out.add(boros("boros_player", "Canhão Rugidor", attack * BorosDamageRules.playerRoaringCannon(form == 2), 1, only, ""));
            collapsingStar(out, "boros_player", attack, only, "");
        }
    }

    /**
     * The Collapsing Star Roaring Cannon on a target at the impact: beam, shockwave and the minimum run of
     * area pulses. Pulses go on while the craters are carved and hit twice where disc and corridor overlap.
     */
    private static void collapsingStar(List<Attack> out, String character, double attack, List<String> forms, String prefix) {
        String name = "Canhão Rugidor Explosão Estelar";
        double shockwave = Math.max(BorosDamageRules.CSRC_MIN_SHOCKWAVE, attack * BorosDamageRules.CSRC_SHOCKWAVE);
        out.add(boros(character, name, "feixe", Math.max(BorosDamageRules.CSRC_MIN_DIRECT, attack * BorosDamageRules.CSRC_DIRECT),
                1, forms, prefix + "tudo ×0,4 a ×1 pela energia gasta"));
        out.add(boros(character, name, "onda de choque", shockwave, 1, forms, "no centro do impacto; cai até 25% na borda"));
        out.add(boros(character, name, "pulsos fortes", shockwave, BorosDamageRules.CSRC_FULL_PULSES, forms,
                "um a cada " + BorosDamageRules.CSRC_PULSE_INTERVAL_MS + " ms; dois por pulso para quem está no disco e no corredor do feixe"));
        out.add(boros(character, name, "pulsos fracos (mínimo)", shockwave * BorosDamageRules.CSRC_SOFT_PULSE,
                BorosDamageRules.CSRC_MIN_PULSES - BorosDamageRules.CSRC_FULL_PULSES, forms,
                "seguem enquanto a cratera é escavada, até " + BorosDamageRules.CSRC_MAX_PULSES + " pulsos no total"));
    }

    private static Attack boros(String character, String technique, String input, double perHit, int hits,
                                List<String> forms, String note) {
        return new Attack(character, technique, input, "", "BOROS", perHit, hits, false, forms, note);
    }

    private static Attack boros(String character, String technique, double perHit, int hits, List<String> forms, String note) {
        return new Attack(character, technique, "", "", "BOROS", perHit, hits, false, forms, note);
    }

    // ---------------------------------------------------------------- JSON

    /** Every registered strike the sheet does not use (with the reason), so a forgotten one fails the test. */
    public static final Map<String, String> UNUSED_STRIKES = Map.of(
            GarouContent.NUCLEAR_GRAVITY_STRIKE.toString(), "golpe antigo do Nuclear Gravity, sem uso desde a barragem");

    public static String json(Sheet sheet) {
        StringBuilder out = new StringBuilder("{\n  \"forms\": [\n");
        for (int i = 0; i < sheet.forms().size(); i++) {
            Form f = sheet.forms().get(i);
            out.append("    {").append(kv("character", f.character())).append(", ").append(kv("id", f.id())).append(", ")
                    .append(kv("name", f.name())).append(", ").append(kv("health", f.health())).append(", ")
                    .append(kv("strength", f.strength())).append(", ").append(kv("taken", f.taken())).append(", ")
                    .append(kv("resistance", f.resistance())).append(", ").append(kv("capShare", f.capShare())).append(", ")
                    .append(kv("seriousShare", f.seriousShare())).append(", ").append("\"immune\": ").append(f.immune()).append(", ")
                    .append(kv("refillSeconds", f.refillSeconds())).append(", ").append(kv("regen", f.regen())).append(", ")
                    .append(kv("reserve", f.reserve())).append('}')
                    .append(i < sheet.forms().size() - 1 ? ",\n" : "\n");
        }
        out.append("  ],\n  \"attacks\": [\n");
        for (int i = 0; i < sheet.attacks().size(); i++) {
            Attack a = sheet.attacks().get(i);
            out.append("    {").append(kv("character", a.character())).append(", ").append(kv("technique", a.technique())).append(", ")
                    .append(kv("input", a.input())).append(", ").append(kv("strike", a.strike())).append(", ")
                    .append(kv("tier", a.tier())).append(", ").append(kv("perHit", a.perHit())).append(", ")
                    .append("\"hits\": ").append(a.hits()).append(", \"scales\": ").append(a.scales()).append(", \"forms\": ");
            if (a.forms() == null) out.append("null");
            else out.append('[').append(String.join(", ", a.forms().stream().map(BalanceSheet::quote).toList())).append(']');
            out.append(", ").append(kv("note", a.note())).append('}').append(i < sheet.attacks().size() - 1 ? ",\n" : "\n");
        }
        return out.append("  ]\n}\n").toString();
    }

    private static String kv(String key, String value) { return quote(key) + ": " + quote(value); }
    private static String kv(String key, double value) { return quote(key) + ": " + number(value); }

    private static String number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e17) return String.format(Locale.ROOT, "%.0f", value);
        return String.format(Locale.ROOT, "%.6g", value);
    }

    private static String quote(String value) {
        return '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static String fmt(double value) {
        return value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.2f", value).replace('.', ',');
    }

    /** Strikes registered by the content that appear nowhere in the sheet (and are not listed as unused). */
    public static Set<String> missingStrikes(PowerRegistries registries, Sheet sheet) {
        Set<String> used = new java.util.HashSet<>();
        sheet.attacks().forEach(a -> used.add(a.strike()));
        Set<String> missing = new java.util.TreeSet<>();
        for (Id id : registries.strikes.ids())
            if (!used.contains(id.toString()) && !UNUSED_STRIKES.containsKey(id.toString())) missing.add(id.toString());
        return missing;
    }

    /** The consecutive punches' wave count, as a cross-check of the timeline reading. */
    public static int consecutivePunchWaves() { return ConsecutiveNormalPunches.WAVE_TICKS.size(); }
}
