
# Human instructions vs AI conclusions
Keep clear separation. Some files hold instructions and they mustn't be edited by an agent unless explicitely asked to. It is often possible to infer, which files are human-written.

Some files are deliberately underspecified. Let's say that there is `Plan.md` file. In this case, `PlanAgent.md` should fill in the gaps with open questions, recommended solutions and other things worth remembering that were found out in the process (e.g. while a conversation with an agent and weren't written by a human to a relevant file).

It is important that all conclusions are well structured across all directories and files. All the files should also be focused, concise and mustn't repeat information (pay attention to coupling). Thanks to all of it, it is feasible to review them and make them better cheaper.

# Planning and documentation
Each relevant aspect of the app development has it's directory. Directories usually include files related to the next stages of the plan. They can also contain research, documentation or general instructions/conclusions etc.

# Git policy
Don't push and modify anything on the internet unless explicitely asked to. All git operations should be performed on the offline repo copy.

# Findings unrelated to a task
When you find something unrelated to the main task, document it in an apropriate place. For example, when you find a possible bug, make a note where it is.
