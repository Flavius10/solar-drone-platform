import yaml
S = yaml.safe_load(open("sources.yaml"))
items = [x for x in S["roboflow"] if x["name"] != "rgb_birddrop"]
have = {x["name"] for x in items}
for name, ws, pr in [
    ("birddrop_a", "solar-panel-a5cyn", "dusty-and-bird-droppings"),
    ("birddrop_c", "research-smnje", "bird-drop-detection-aiuff"),
    ("pv_faults", "superfly", "pv_faults_yolo"),
]:
    if name not in have:
        items.append({"name": name, "workspace": ws, "project": pr, "version": 1})
# birddrop_b / birddrop_d were not checked; keep them out
items = [x for x in items if x["name"] not in ("birddrop_b", "birddrop_d")]
S["roboflow"] = items
yaml.safe_dump(S, open("sources.yaml", "w"), sort_keys=False)

C = yaml.safe_load(open("classes.yaml"))
def add(lst, vals):
    for v in vals:
        if v not in lst:
            lst.append(v)
add(C["aliases"]["CRACK"], ["physical damage"])
add(C["background"], ["non defective"])
add(C["drop"], ["ground", "water", "snow", "old leaf", "dust partical", "dusdusty", "dusty", "electrical damage"])
yaml.safe_dump(C, open("classes.yaml", "w"), sort_keys=False)
print([x["name"] for x in items])
