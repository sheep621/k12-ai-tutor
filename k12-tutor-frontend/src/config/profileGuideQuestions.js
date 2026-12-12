const SUBJECT_CONTEXT = {
  人工智能通识: {
    related: '语音助手、图片识别、智能推荐或机器人',
    interests: '机器人、AI绘画、智能设备、编程或创意设计',
    task: '图片识别或智能工具操作小任务',
    project: '智能小作品'
  },
  信息科技: {
    related: '电脑、平板、键盘、文件管理或简单编程',
    interests: '电脑操作、动画、编程闯关、机器人或创意设计',
    task: '电脑操作或编程小任务',
    project: '电脑或编程小作品'
  },
  语文: {
    related: '认字、阅读、写话、古诗或讲故事',
    interests: '故事、古诗、看图表达、朗读或写作',
    task: '阅读、写字或表达任务',
    project: '阅读或表达作品'
  },
  数学: {
    related: '数字、计算、图形、测量或生活中的数学问题',
    interests: '计算闯关、图形拼搭、推理、生活问题或数学实验',
    task: '计算、图形或推理任务',
    project: '数学探究任务'
  },
  英语: {
    related: '字母、单词、英文儿歌、简单对话或英文故事',
    interests: '英文儿歌、配音、单词游戏、对话或故事',
    task: '听读、单词或简单表达任务',
    project: '英语听说或表达作品'
  }
}

const DEFAULT_CONTEXT = {
  related: '生活、课堂或网络中与这门课有关的内容',
  interests: '故事、图片、视频、例题、游戏或动手体验',
  task: '与这门课有关的小任务',
  project: '动手实践作品'
}

function contextFor(subject) {
  return SUBJECT_CONTEXT[subject] || DEFAULT_CONTEXT
}

function youngerQuestions(subject, stage) {
  const context = contextFor(subject)
  const isLowGrade = Number(stage) === 1
  const timeExample = isLowGrade ? '每天十到十五分钟，大人提醒后能做完' : '每天二十分钟，大多数时候能按时完成'
  const focusExample = isLowGrade ? '放学后学习，能专心十分钟，学完愿意再看一次' : '晚上固定时间学习，能专心二十分钟，学完会简单复习'

  return [
    {
      key: 'knowledgeMastery',
      text: `我们准备开始学习${subject}。你以前在生活、故事、游戏或课堂里，接触过${context.related}吗？你记得自己做过什么？如果没有接触过，也可以直接说“还没有”。`,
      hint: `你可以这样说：我接触过${context.related}中的……，做过……，但还不会……；或者：我以前还没有接触过。`
    },
    {
      key: 'learningInvestment',
      text: `以后学习${subject}时，你一天愿意学多久？大人提醒以后，你通常能不能把当天的小任务做完？`,
      hint: `你可以这样说：${timeExample}；也可以按照自己的真实情况说。`
    },
    {
      key: 'learningInterest',
      text: `学习${subject}时，你更喜欢哪些内容和方法？比如${context.interests}，也可以说你自己的想法。`,
      hint: `你可以这样说：在${context.interests}里，我最喜欢……；学习时我喜欢先……，再……。`
    },
    {
      key: 'errorReflection',
      text: `假如你在完成${context.task}时第一次做错了，你通常会怎么办？`,
      hint: `你可以这样说：完成${context.task}出错时，我会……；改完后会再试一次。`
    },
    {
      key: 'practiceApplication',
      text: `看过老师示范以后，你愿意自己完成一个${context.project}吗？你更喜欢自己试、跟着一步一步做，还是需要别人多帮一会儿？`,
      hint: `你可以这样说：做${context.project}时，我想先跟着做一遍，再自己试；或者：我喜欢自己想办法完成。`
    },
    {
      key: 'learningHabit',
      text: `平时学习新东西时，你通常什么时候开始？大约能专心多久？学完以后会不会再看一遍？`,
      hint: `你可以这样说：${focusExample}。`
    }
  ]
}

function secondaryQuestions(subject, stage) {
  const context = contextFor(subject)
  const isHighSchool = Number(stage) === 4
  const timeExample = isHighSchool
    ? '工作日每天四十五分钟，周末一到两小时，大多数任务能按计划完成'
    : '工作日每天三十分钟，周末一小时，大多数任务能完成'

  return [
    {
      key: 'knowledgeMastery',
      text: `在正式开始本年级的${subject}学习前，你接触过${context.related}中的哪些内容？请说说做过什么；如果从未接触过，直接说明即可。`,
      hint: `例如：以前接触过${context.related}中的……，做过……，遇到……时需要帮助；或者：以前没有系统学过${subject}。`
    },
    {
      key: 'learningInvestment',
      text: `接下来学习${subject}，你每周大约能安排多少时间？过去一段时间里，你通常能按计划完成学习任务吗？`,
      hint: `例如：${timeExample}。请按真实情况填写，不需要写理想目标。`
    },
    {
      key: 'learningInterest',
      text: `学习${subject}时，${context.interests}中哪些内容更吸引你？你更愿意通过视频、图示、讲解、练习还是动手任务来学习？`,
      hint: `例如：在${context.interests}里，我对……更感兴趣；喜欢先通过……了解，再用……练习。`
    },
    {
      key: 'errorReflection',
      text: `假如你在完成${context.task}时出现错误，你通常怎样找到原因，并确认自己已经改会了？`,
      hint: `例如：完成${context.task}出错时，先核对步骤并说明原因，再独立重做一次确认已经改会。`
    },
    {
      key: 'practiceApplication',
      text: `看过一个完整示例后，让你独立完成一个${context.project}，你通常能做到哪一步？哪些地方可能需要提示？`,
      hint: `例如：做${context.project}时，能跟着示例完成，独立设计步骤时需要提示；或者：能自己设计、完成并检查结果。`
    },
    {
      key: 'learningHabit',
      text: `平时开始一项学习任务时，你怎样安排时间、保持专注并完成复习？`,
      hint: '例如：固定晚间学习，先列出任务，完成后整理问题并安排复习；也可以说明目前还没有固定习惯。'
    }
  ]
}

export function createProfileGuideQuestions(stage, subject) {
  const normalizedSubject = String(subject || '这门课').trim() || '这门课'
  return Number(stage) <= 2
    ? youngerQuestions(normalizedSubject, stage)
    : secondaryQuestions(normalizedSubject, stage)
}
