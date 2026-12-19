s = open("train.py").read()
if "--cache" not in s:
    s = s.replace('    parser.add_argument("--resume", action="store_true")',
                  '    parser.add_argument("--cache", default="False", help="ram = images in RAM (faster on slow disks), False = off")\n    parser.add_argument("--resume", action="store_true")')
    s = s.replace("            workers=args.workers,\n", "            workers=args.workers,\n            cache=(False if args.cache.lower() == 'false' else args.cache),\n")
    open("train.py", "w").write(s)
print("--cache" in s, s.count("cache=("))
