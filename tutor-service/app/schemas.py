from typing import Annotated
from pydantic import BaseModel, ConfigDict, Field, StringConstraints

Text = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=10000)]


class Exchange(BaseModel):
    model_config = ConfigDict(extra="forbid")
    student: Text
    tutor: Text


class TutorRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    question: Text
    answerKey: Text
    wrongAnswer: Text
    message: Text
    hint: Text | None = None
    options: list[Text] = Field(default_factory=list, max_length=100)
    history: list[Exchange] = Field(default_factory=list, max_length=10)
    chat: bool = True
    tokenBudget: int = Field(default=20000, ge=0)

    def model_post_init(self, context):
        if self.chat and len(self.message) > 1000:
            raise ValueError("Chat messages must be at most 1000 characters")
