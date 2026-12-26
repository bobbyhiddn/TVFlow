"""What a phone may change in the home dashboard. Each action edits data in place.
Check every value: it came from a phone."""


def score(data, team, by):
    teams = data.get("teams", [])
    if not isinstance(team, int) or isinstance(team, bool) or team not in range(len(teams)):
        raise ValueError("That is not a team.")
    if by not in (-1, 1):
        raise ValueError("That is not a score change.")
    teams[team]["score"] = max(0, teams[team]["score"] + by)


def reset(data):
    for t in data.get("teams", []):
        t["score"] = 0


def add_team(data):
    teams = data.setdefault("teams", [])
    if len(teams) >= 6:
        raise ValueError("Six participants is the limit.")
    teams.append({"name": f"Player {len(teams) + 1}", "score": 0})


def remove_team(data):
    teams = data.get("teams", [])
    if len(teams) <= 1:
        raise ValueError("Keep at least one participant.")
    teams.pop()


def stop_video(data):
    data["video"] = {}

ACTIONS = {"score": score, "reset": reset, "add_team": add_team,
           "remove_team": remove_team, "stop_video": stop_video}
