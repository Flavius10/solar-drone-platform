import yaml
C = yaml.safe_load(open("classes.yaml"))
A = C["aliases"]
if "dust" in A["SOILING_MODERATE"]:
    A["SOILING_MODERATE"].remove("dust")
if "dust" not in A["SOILING_LIGHT"]:
    A["SOILING_LIGHT"].append("dust")
yaml.safe_dump(C, open("classes.yaml", "w"), sort_keys=False)
print(A["SOILING_LIGHT"], A["SOILING_MODERATE"], A["SOILING_HEAVY"])
