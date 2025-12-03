# 🤖 Golden Dragon AI Trading System - Complete Setup & Usage Guide

## 📋 Table of Contents
- [Prerequisites](#-prerequisites)
- [Installation](#-installation)
- [Quick Start](#-quick-start)
- [Standard Trading Mode](#-standard-trading-mode)
- [🤖 AI Trading Mode](#-ai-trading-mode)
- [Account Management](#-account-management)
- [Monitoring & Security](#-monitoring--security)
- [Troubleshooting](#-troubleshooting)
- [Best Practices](#-best-practices)

---

## 📋 Prerequisites

### **Required Software:**
- **Java 21+** - Download from [Oracle Java](https://www.oracle.com/java/technologies/downloads/)
- **Maven 3.8+** - Download from [Apache Maven](https://maven.apache.org/download.cgi)
- **Git** - Download from [Git SCM](https://git-scm.com/downloads)

### **Tinkoff API Requirements:**
- **Tinkoff Sandbox Account** - Create at [Tinkoff Invest](https://www.tinkoff.ru/invest/)
- **Sandbox API Token** - Generate from your Tinkoff account settings

### **What is Sandbox Mode?**
- 🛡️ **100% Safe** - No real money involved
- 🎮 **Virtual Trading** - Uses simulated funds
- 📊 **Real Market Data** - Live prices and market conditions
- 🤖 **Full AI Testing** - Test AI strategies risk-free

---

## 🛠️ Installation

### 1. **Clone the Repository**
```bash
git clone <repository-url>
cd golden-dragon
```

### 2. **Configure API Token**
```bash
# Create secure directory for token
mkdir -p config

# Add your sandbox token (replace with your actual token)
echo "YOUR_SANDBOX_API_TOKEN_HERE" > config/api_token.txt

# Set proper permissions
chmod 600 config/api_token.txt
```

### 3. **Build the Application**
```bash
# Clean and compile
mvn clean compile

# Run tests (optional)
mvn test

# Package the application
mvn package -DskipTests
```

### 4. **Run the Application**
```bash
# Option 1: Using Maven (recommended for development)
mvn javafx:run

# Option 2: Using packaged JAR
java -jar target/golden-dragon-*.jar

# Option 3: With custom memory allocation
java -Xmx2G -jar target/golden-dragon-*.jar
```

---

## 🚀 Quick Start

### **Step 1: Launch Application**
1. Run the application using one of the methods above
2. Wait for the UI to load completely

### **Step 2: Connect to Tinkoff API**
1. Copy your **Sandbox API Token**
2. Paste it in the "Токен" field
3. Click **"Подключиться"** (Connect)
4. Wait for: `✅ API успешно подключено!`

### **Step 3: Choose Your Trading Mode**

#### **Option A: Standard Trading**
- Select instruments manually
- Choose trading strategies
- Monitor signals yourself

#### **Option B: AI Autonomous Trading** ⭐ **Recommended**
- Click **"🤖 Включить AI"**
- AI handles everything automatically
- Monitor AI decisions and performance

---

## 📊 Standard Trading Mode

### **Configuration Steps**

#### **1. Select Trading Instruments**
```
📋 Available Instruments (example):
- SBER Сбербанк
- GAZP Газпром
- LKOH Лукойл
- YNDX Яндекс
```
- Click instruments to select (Ctrl+Click for multiple)
- Add favorites with **"★ Добавить в избранное"**
- Switch between tabs: "Инструменты" ↔ "Избранное"

#### **2. Choose Time Intervals**
- **1 минута** - Best for scalping and quick trades
- **5 минут** - Best for intraday strategies

#### **3. Select Trading Strategies**
Available strategies:
- ✅ **MACD Strategy** - Trend following
- ✅ **RSI Strategy** - Overbought/oversold signals
- ✅ **Bollinger Bands** - Volatility-based entries
- ✅ **Moving Average** - Trend direction
- ✅ **Volume Analysis** - Volume-based confirmations

#### **4. Start Trading**
1. Select your preferred instruments
2. Choose 1+ trading strategies
3. Set your time interval
4. Click **"🚀 Запуск"** (Start)

### **Monitoring Standard Trading**
- **📈 Signals Table** - Real-time trading signals
- **📊 Positions Table** - Your open positions
- **📋 Orders Table** - Active and historical orders
- **📝 Activity Log** - All trading activities

---

## 🤖 AI Trading Mode

### **🎯 What AI Does Automatically:**

#### **🧠 Market Intelligence**
- **Real-time Pattern Recognition** - Detects chart patterns
- **Technical Analysis** - Calculates indicators automatically
- **Market Condition Analysis** - Identifies bull/bear/sideways markets
- **Volume Analysis** - Detects unusual volume patterns

#### **🎯 Smart Decision Making**
- **Optimal Entry Timing** - When to buy/sell
- **Dynamic Strategy Selection** - Chooses best strategies for conditions
- **Risk Assessment** - Calculates position sizes and stops
- **Profit Optimization** - Maximizes win rates and profit factors

#### **📚 Learning & Adaptation**
- **Performance Tracking** - Learns from every trade
- **Strategy Optimization** - Adapts based on success rates
- **Market Adaptation** - Adjusts to changing conditions
- **Pattern Learning** - Recognizes recurring patterns

#### **🛡️ Risk Protection**
- **Automatic Stop-loss** - Prevents large losses
- **Drawdown Protection** - Limits maximum losses
- **Consecutive Loss Detection** - Pauses trading on losing streaks
- **Position Size Limits** - Controls risk per trade

### **🚀 Enable AI Master Mode**

#### **Step 1: Connect API**
Ensure you're connected to Tinkoff API (see Quick Start)

#### **Step 2: Activate AI**
1. Find the AI Control Panel
2. Click **"🤖 Включить AI"** (Enable AI)
3. Status should change to: **"🤖 AI: Активен"**

#### **Step 3: Start Autonomous Trading**
1. Select instruments (just like standard mode)
2. Choose your preferred time interval
3. Click **"🚀 Запуск"**
4. **AI will handle everything else automatically!**

### **🔍 Monitoring AI Activity**

#### **AI Decisions Table**
```
🤖 Recent AI Decisions:
┌─────────────┬──────────┬──────────────┬─────────────────┐
│ Инструмент  │ Действие │ Уверенность  │ Причина         │
├─────────────┼──────────┼──────────────┼─────────────────┤
│ SBER        │ BUY      │ 85.3%        │ MACD crossover  │
│ GAZP        │ HOLD     │ 72.1%        │ Sideways market │
│ LKOH        │ SELL     │ 91.2%        │ RSI overbought │
└─────────────┴──────────┴──────────────┴─────────────────┘
```

#### **AI Status Indicators**
- **🤖 AI Status:** Активен/Неактивен
- **📊 Confidence Level:** Current decision confidence (0-100%)
- **🎯 Active Strategies:** Number of active AI strategies
- **🛡️ Risk Status:** Нормальный/Высокий

#### **AI Control Buttons**
- **🤖 Включить/Отключить AI** - Toggle autonomous trading
- **⚙️ AI Конфигурация** - View current AI settings and parameters
- **📊 AI Производительность** - Detailed performance statistics
- **🛡️ Риск-менеджмент** - Risk protection status and history

#### **AI Performance Metrics**
```
📊 AI Performance Summary:
- Всего инструментов: 3
- Под защитой: 0
- Сделок: 47
- Винрейт: 68.1%
- Профит-фактор: 2.34
- Макс. просадка: 3.2%
- Коэф. Шарпа: 1.87
```

---

## 💰 Account Management

### **Portfolio Overview**
- **💰 Balance Label** - Current account value (RUB)
- **📊 Positions Table** - All open positions with real-time P&L
- **📈 P&L Color Coding:**
  - 🟢 **Green** - Profitable positions
  - 🔴 **Red** - Losing positions
  - ⚪ **White** - Breakeven

### **Account Operations**
- **💰 Пополнить** - Add virtual sandbox funds
  - Enter amount (e.g., 10000 for 10,000 RUB)
  - Click deposit button
  - Funds added instantly in sandbox

- **🔄 Обновить** - Refresh portfolio and balances

- **📊 Закрыть** - Close individual positions
  - Click "Закрыть" button in positions table
  - Position closed at market price

### **Position Management**
```
📋 Positions Table Columns:
- Инструмент - Ticker symbol
- Тип - Акция/Фьючерс/etc
- Количество - Position size
- Цена входа - Entry price
- Текущая цена - Current price
- P/L % - Profit/Loss percentage
- Стоп-лосс - Stop loss price
- Тейк-профит - Take profit price
- Действие - Close button
```

---

## 🔍 Monitoring & Security

### **System Status Dashboard**
```
🔒 Безопасность: Активна          - Security system status
🌐 API: Подключено               - API connection status
✅ Система: Здорова              - Overall system health
🤖 AI: Активен                  - AI trading status
```

### **Security Features**
- **🔒 Encrypted Credential Manager** - Secure token storage
- **🛡️ Risk Management** - Multiple protection layers
- **📊 System Health Monitor** - Real-time system monitoring
- **🚨 Alert Manager** - Automatic alerts for issues

### **Monitoring Tools**
- **📊 Показать метрики** - View detailed system metrics
  - System uptime
  - Memory/CPU usage
  - Signal count
  - Error count
  - Performance metrics

- **🔒 Управление безопасностью** - Security settings
  - Master password management
  - Token management
  - Security logs

- **🔄 Обновить статус** - Refresh all system statuses

---

## ⚠️ Troubleshooting

### **Common Issues & Solutions**

#### **❌ API Connection Problems**
```
Error: "Не удалось подключиться. Проверьте токен и интернет."
```
**Solutions:**
1. Verify your sandbox token is correct
2. Ensure token has sandbox permissions
3. Check internet connection
4. Try reconnecting after 30 seconds

#### **⚠️ AI Won't Activate**
```
Error: "AI недоступен: AI-движок не инициализирован"
```
**Solutions:**
1. Ensure API is connected first
2. Wait for full initialization
3. Check system health status
4. Restart application if needed

#### **📊 No Trading Signals**
```
Error: "Выберите хотя бы одну стратегию для запуска"
```
**Solutions:**
1. Select at least one trading strategy
2. Choose at least one instrument
3. Ensure market is open
4. Check data connection

#### **🐛 Application Crashes**
**Solutions:**
1. Check Java version (requires Java 21+)
2. Increase memory allocation: `-Xmx2G`
3. Check system requirements
4. Review error logs

### **Performance Issues**

#### **Slow Performance**
1. **Check System Resources:** Click "📊 Показать метрики"
2. **Reduce Instrument Count:** Start with 2-3 instruments
3. **Increase Memory:** Use `-Xmx4G` Java option
4. **Close Other Applications:** Free up system resources

#### **High Memory Usage**
1. **Restart Application:** Fresh start clears memory
2. **Reduce AI Activity:** Disable AI if not needed
3. **Check Logs:** Look for memory leaks
4. **Monitor Progress:** Watch AI decision frequency

---

## 🎯 Best Practices

### **For New Users**

#### **1. Start Small**
- Begin with **2-3 instruments** maximum
- Use **virtual funds** under 50,000 RUB initially
- Monitor closely for the first few hours
- Get comfortable with the interface

#### **2. Understand AI Behavior**
- Watch **AI Decisions Table** for patterns
- Read **AI reasoning** for each decision
- Check **confidence levels** before trusting
- Monitor **performance metrics** daily

#### **3. Use Risk Protection**
- Never disable **risk management**
- Set reasonable **position size limits**
- Monitor **drawdown levels**
- Use **stop-losses** automatically set by AI

### **For Advanced Users**

#### **1. Portfolio Diversification**
- Spread across **different sectors**
- Include **both stocks and futures**
- Consider **different market caps**
- Balance **volatility levels**

#### **2. Performance Optimization**
- Monitor **Sharpe ratio** (>1.0 is good)
- Track **win rate** (>60% is excellent)
- Watch **maximum drawdown** (<10% ideal)
- Analyze **profit factor** (>1.5 recommended)

#### **3. Strategy Analysis**
- Review **AI decision patterns**
- Identify **best-performing instruments**
- Understand **market condition correlations**
- Optimize **time intervals** for each instrument

### **🛡️ Safety Guidelines**

#### **Always Remember:**
- 🛡️ **This is Sandbox Mode** - No real money risk
- 🤖 **AI has Risk Protection** - Automatic safety measures
- 📊 **Monitor Performance** - Regular checks recommended
- 🔍 **Stay Informed** - Understand what AI is doing
- ⚡ **Start Small** - Scale up gradually

#### **Risk Management Best Practices:**
- ✅ Keep daily losses under 5%
- ✅ Monitor consecutive losses (AI auto-pauses at 5+)
- ✅ Check drawdown levels regularly
- ✅ Diversify across instruments
- ✅ Review AI decisions periodically

---

## 🎉 Quick Reference

### **Keyboard Shortcuts**
- `Ctrl+N` - New connection
- `Ctrl+S` - Start trading
- `Ctrl+T` - Stop trading
- `Ctrl+R` - Refresh status
- `F5` - Refresh data
- `Esc` - Cancel dialogs

### **Important Status Colors**
- 🟢 **Green** - Active/Healthy/Profitable
- 🔴 **Red** - Stopped/Error/Losing
- 🟡 **Yellow** - Warning/Caution
- 🔵 **Blue** - Information/Neutral
- ⚪ **White** - Normal/Default

### **Decision Confidence Levels**
- **90-100%** - Very High (🟢 Strong signal)
- **70-89%** - High (🟡 Good signal)
- **50-69%** - Medium (⚪ Consider carefully)
- **Below 50%** - Low (🔴 Weak signal)

---

## 📞 Support

### **System Requirements**
- **OS:** Windows 10+, macOS 10.15+, Linux (Ubuntu 18.04+)
- **Java:** OpenJDK 21 or Oracle Java 21
- **Memory:** Minimum 2GB RAM (4GB recommended)
- **Storage:** 500MB free space
- **Network:** Stable internet connection

### **Getting Help**
1. **Check Logs** - Review application output for errors
2. **Monitor Status** - Use built-in monitoring tools
3. **Review Documentation** - Check this guide first
4. **Restart Application** - Often fixes temporary issues

---

## 🏁 Conclusion

🎊 **Congratulations!** You now have a fully autonomous AI trading system that can:

- 🧠 **Analyze markets** in real-time
- 🎯 **Make intelligent decisions** automatically
- 📚 **Learn from experience** and improve
- 🛡️ **Protect against losses** automatically
- 📊 **Provide full transparency** of all decisions

### **Recommended Starting Path:**
1. **Day 1-3:** Standard trading with 2 instruments
2. **Day 4-7:** Enable AI with monitoring
3. **Week 2+:** Full autonomous AI trading
4. **Ongoing:** Monitor performance and optimize

**🚀 Your AI trading journey begins now!** The system is designed to be safe, educational, and potentially profitable - all while operating in a risk-free sandbox environment.

---

**⚡ Happy Trading with AI!** 🤖💰📈