export type Chat = {
  id: number
  title: string
  createdAt: string
  updatedAt: string
  archived: boolean
}

export type ChatMessage = {
  id: number
  chatId: number
  role: 'USER' | 'ASSISTANT'
  content: string
  createdAt: string
}
