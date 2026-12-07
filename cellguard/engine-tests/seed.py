#!/usr/bin/env python3
"""Seed the fake iptables simulator with an Android-like filter table.

The seeded table mimics what netd installs on a stock Pixel:
  OUTPUT -> fw_OUTPUT, plus chains owned by other components.
CELLGUARD must add its own jump and never touch these.
"""
import json
import sys

state_path = sys.argv[1]

base = {
    "chains": {
        "INPUT": [["-j", "fw_INPUT"]],
        "OUTPUT": [["-j", "fw_OUTPUT"]],
        "FORWARD": [["-j", "fw_FORWARD"]],
        "fw_INPUT": [],
        "fw_OUTPUT": [
            ["-m", "owner", "--uid-owner", "10100", "-j", "REJECT"],
        ],
        "fw_FORWARD": [],
        "bw_OUTPUT": [],
        "bw_INPUT": [],
        "natctrl_FORCE_DROP": [],
    },
    "policy": {
        "INPUT": "ACCEPT",
        "OUTPUT": "ACCEPT",
        "FORWARD": "ACCEPT",
    },
}

data = {"4": json.loads(json.dumps(base)), "6": json.loads(json.dumps(base))}
with open(state_path, "w") as fh:
    json.dump(data, fh, indent=1)
print("seeded", state_path)
