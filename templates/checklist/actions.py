"""What a phone may change. Each action gets the data and edits it in place. Check every value: it came from a phone."""


def tick(data, job):
    if not isinstance(job, int) or isinstance(job, bool) or not 0 <= job < len(data["jobs"]):
        raise ValueError("There is no job like that.")
    data["jobs"][job]["done"] = not data["jobs"][job]["done"]


ACTIONS = {"tick": tick}
