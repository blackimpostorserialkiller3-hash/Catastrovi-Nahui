import json
import os
import sys

RES = sys.argv[1]
A = os.path.join(RES, "assets", "catastrophes")
D = os.path.join(RES, "data", "catastrophes")
for p in (os.path.join(A, "lang"), os.path.join(A, "models", "item"), os.path.join(D, "recipes"),
          os.path.join(D, "loot_tables", "entities")):
    os.makedirs(p, exist_ok=True)


def dump(path, obj):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")


ru = {
    "itemGroup.catastrophes": "Катастрофы",
    "item.catastrophes.black_hole_core": "Ядро чёрной дыры",
    "item.catastrophes.small_rift_seed": "Семя малого разлома",
    "item.catastrophes.giant_rift_seed": "Семя гигантского разлома",
    "item.catastrophes.reality_shard": "Осколок реальности",
    "item.catastrophes.stability_charm": "Талисман стабильности",
    "item.catastrophes.rift_heart": "Сердце разлома",
    "item.catastrophes.visitor_spawn_egg": "Яйцо призыва: Гость из разлома",
    "item.catastrophes.rift_colossus_spawn_egg": "Яйцо призыва: Разломный Колосс",
    "item.catastrophes.reality_shard.tip": "Держит реальность вместе. Из трёх осколков делается Талисман стабильности.",
    "item.catastrophes.stability_charm.tip": "Пока лежит в инвентаре: защищает от эффектов малых разломов и вдвое слабее тянет чёрная дыра.",
    "item.catastrophes.rift_heart.tip": "Трофей за победу над Разломным Колоссом.",
    "item.catastrophes.spawner.tip": "Тестовый предмет: ПКМ по блоку.",
    "entity.catastrophes.black_hole": "Чёрная дыра",
    "entity.catastrophes.flying_block": "Летящий блок",
    "entity.catastrophes.small_rift": "Малый разлом",
    "entity.catastrophes.giant_rift": "Гигантский разлом",
    "entity.catastrophes.rift_colossus": "Разломный Колосс",
    "entity.catastrophes.visitor": "Гость из разлома",
    "entity.catastrophes.visitor.0": "Лоскут",
    "entity.catastrophes.visitor.1": "Помеха",
    "entity.catastrophes.visitor.2": "Эхо",
    "entity.catastrophes.visitor.3": "Штрих",
    "effect.catastrophes.rift_sickness": "Разрывная болезнь",
    "chat.catastrophes.visitor": "<%1$s> %2$s",
    "chat.catastrophes.visitor.repeat": "Гость молчит. Он уже сказал всё, что мог.",
    "story.catastrophes.visitor.arrive": "Гость из другой вселенной: %s",
    "story.catastrophes.visitor.line0": "Я не из этого мира. Здесь пока тихо... слишком тихо. Возьми это.",
    "story.catastrophes.visitor.line1": "Ткань этого мира истончается. Береги осколки реальности: они держат её вместе.",
    "story.catastrophes.visitor.line2": "На седьмой день появятся трещины. Не стой рядом с ними, они нестабильны.",
    "story.catastrophes.visitor.line3": "Завтра небо раскроется. Собери Талисман стабильности, оружие и укрытие!",
    "story.catastrophes.visitor.line4": "Мы опоздали... Беги и готовься!",
    "story.catastrophes.small.title": "Реальность трещит",
    "story.catastrophes.small.subtitle": "Появляются нестабильные разломы. Держись от них подальше.",
    "story.catastrophes.giant.title": "НЕБО РАСКАЛЫВАЕТСЯ",
    "story.catastrophes.giant.subtitle": "Гигантский разлом открылся над миром.",
    "story.catastrophes.boss.title": "ОНО ВЫХОДИТ",
    "story.catastrophes.boss.subtitle": "Разломный Колосс спускается на землю.",
    "story.catastrophes.victory.title": "Разлом закрыт",
    "story.catastrophes.victory.subtitle": "Реальность восстановлена... пока.",
    "command.catastrophes.blackhole": "Чёрная дыра создана",
    "command.catastrophes.smallrift": "Малый разлом создан",
    "command.catastrophes.giantrift": "Гигантский разлом открыт",
    "command.catastrophes.visitor": "Гость появился рядом",
    "command.catastrophes.visitor.fail": "Не удалось найти место для гостя, попробуй ещё раз",
    "command.catastrophes.reset": "Сюжет сброшен",
}

en = {
    "itemGroup.catastrophes": "Catastrophes",
    "item.catastrophes.black_hole_core": "Black Hole Core",
    "item.catastrophes.small_rift_seed": "Small Rift Seed",
    "item.catastrophes.giant_rift_seed": "Giant Rift Seed",
    "item.catastrophes.reality_shard": "Reality Shard",
    "item.catastrophes.stability_charm": "Stability Charm",
    "item.catastrophes.rift_heart": "Rift Heart",
    "item.catastrophes.visitor_spawn_egg": "Rift Visitor Spawn Egg",
    "item.catastrophes.rift_colossus_spawn_egg": "Rift Colossus Spawn Egg",
    "item.catastrophes.reality_shard.tip": "Holds reality together. Three shards make a Stability Charm.",
    "item.catastrophes.stability_charm.tip": "While in your inventory: protects from small rift effects and halves black hole pull.",
    "item.catastrophes.rift_heart.tip": "Trophy for defeating the Rift Colossus.",
    "item.catastrophes.spawner.tip": "Test item: right click a block.",
    "entity.catastrophes.black_hole": "Black Hole",
    "entity.catastrophes.flying_block": "Flying Block",
    "entity.catastrophes.small_rift": "Small Rift",
    "entity.catastrophes.giant_rift": "Giant Rift",
    "entity.catastrophes.rift_colossus": "Rift Colossus",
    "entity.catastrophes.visitor": "Rift Visitor",
    "entity.catastrophes.visitor.0": "Patch",
    "entity.catastrophes.visitor.1": "Static",
    "entity.catastrophes.visitor.2": "Echo",
    "entity.catastrophes.visitor.3": "Sketch",
    "effect.catastrophes.rift_sickness": "Rift Sickness",
    "chat.catastrophes.visitor": "<%1$s> %2$s",
    "chat.catastrophes.visitor.repeat": "The visitor is silent. It already said everything it could.",
    "story.catastrophes.visitor.arrive": "A visitor from another universe: %s",
    "story.catastrophes.visitor.line0": "I am not from this world. It is quiet here... too quiet. Take this.",
    "story.catastrophes.visitor.line1": "The fabric of this world is wearing thin. Keep the reality shards, they hold it together.",
    "story.catastrophes.visitor.line2": "On the seventh day cracks will appear. Stay away from them, they are unstable.",
    "story.catastrophes.visitor.line3": "Tomorrow the sky will split open. Craft a Stability Charm, arm yourself and find shelter!",
    "story.catastrophes.visitor.line4": "We are too late... Run and prepare!",
    "story.catastrophes.small.title": "Reality is cracking",
    "story.catastrophes.small.subtitle": "Unstable rifts are appearing. Keep away from them.",
    "story.catastrophes.giant.title": "THE SKY SPLITS",
    "story.catastrophes.giant.subtitle": "A giant rift has opened above the world.",
    "story.catastrophes.boss.title": "IT COMES",
    "story.catastrophes.boss.subtitle": "The Rift Colossus descends to the ground.",
    "story.catastrophes.victory.title": "The rift is closed",
    "story.catastrophes.victory.subtitle": "Reality is restored... for now.",
    "command.catastrophes.blackhole": "Black hole created",
    "command.catastrophes.smallrift": "Small rift created",
    "command.catastrophes.giantrift": "Giant rift opened",
    "command.catastrophes.visitor": "A visitor appeared nearby",
    "command.catastrophes.visitor.fail": "Could not find a spot for the visitor, try again",
    "command.catastrophes.reset": "Story reset",
}
dump(os.path.join(A, "lang", "ru_ru.json"), ru)
dump(os.path.join(A, "lang", "en_us.json"), en)

for name in ("black_hole_core", "small_rift_seed", "giant_rift_seed", "reality_shard", "stability_charm", "rift_heart"):
    dump(os.path.join(A, "models", "item", name + ".json"),
         {"parent": "minecraft:item/generated", "textures": {"layer0": "catastrophes:item/" + name}})
for name in ("visitor_spawn_egg", "rift_colossus_spawn_egg"):
    dump(os.path.join(A, "models", "item", name + ".json"), {"parent": "minecraft:item/template_spawn_egg"})

dump(os.path.join(D, "recipes", "stability_charm.json"), {
    "type": "minecraft:crafting_shapeless",
    "category": "equipment",
    "ingredients": [
        {"item": "catastrophes:reality_shard"}, {"item": "catastrophes:reality_shard"},
        {"item": "catastrophes:reality_shard"}, {"item": "minecraft:ender_pearl"},
        {"item": "minecraft:gold_ingot"},
    ],
    "result": {"item": "catastrophes:stability_charm"},
})


def pool(item, lo=None, hi=None):
    entry = {"type": "minecraft:item", "name": item}
    if lo is not None:
        entry["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return {"rolls": 1, "entries": [entry]}


dump(os.path.join(D, "loot_tables", "entities", "rift_colossus.json"), {
    "type": "minecraft:entity",
    "pools": [pool("catastrophes:rift_heart"), pool("catastrophes:reality_shard", 8, 16),
              pool("minecraft:netherite_scrap", 2, 5)],
})
print("data done")
