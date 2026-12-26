"""What a phone may change. Each action gets the data and edits it in place. Check every value: it came from a phone."""


def score(data, team, by):
    if team not in range(len(data["teams"])) or by not in (-1, 1):
        raise ValueError("That is not a score change.")
    data["teams"][team]["score"] = max(0, data["teams"][team]["score"] + by)


def reset(data):
    for t in data["teams"]:
        t["score"] = 0


ACTIONS = {"score": score, "reset": reset}
